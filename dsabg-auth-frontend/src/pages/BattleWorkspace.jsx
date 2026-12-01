import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import Editor, { loader } from '@monaco-editor/react';
import * as monaco from 'monaco-editor';
import { Client } from '@stomp/stompjs';
import { Link, Navigate, useLocation, useNavigate, useParams } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import {
    completeBattleRoom,
    getRoomDetails,
    getRoomErrorMessage,
    leaveRoom
} from '../services/roomService';
import { getAllPublishedProblems, getProblemErrorMessage } from '../services/problemService';
import {
    getJudgeErrorMessage,
    getProblemLanguageConfig,
    runCode,
    submitCode
} from '../services/judgeService';
import {
    getBattleErrorMessage,
    getBattleResults,
    getBattleWebSocketUrl,
    getCurrentBattle
} from '../services/battleService';
import MatchResult from '../components/battle/MatchResult';
import TeamProblemBoard from '../components/battle/TeamProblemBoard';
import ProblemMarkdown from '../components/problems/ProblemMarkdown';
import '../styles/BattleWorkspace.css';
import '../styles/BattleArena.css';

loader.config({ monaco });

const normalizeBattleResult = (result) => {
    if (!result || typeof result !== 'object') return null;

    const teamResults = Array.isArray(result.teamResults) ? result.teamResults : [];
    const teamA = teamResults.find((team) => team?.team === 'A' || team?.team === 'TEAM_A');
    const teamB = teamResults.find((team) => team?.team === 'B' || team?.team === 'TEAM_B');
    const winner = result.winningTeam === 'TEAM_A' ? 'A'
        : result.winningTeam === 'TEAM_B' ? 'B'
            : result.winningTeam;
    const winnerMvp = winner === 'A' ? teamA?.mvp : winner === 'B' ? teamB?.mvp : null;

    return {
        ...result,
        winningTeam: winner,
        teamASolved: result.teamASolved ?? teamA?.solvedProblems,
        teamBSolved: result.teamBSolved ?? teamB?.solvedProblems,
        mvp: result.mvp ?? winnerMvp
    };
};

const LANGUAGES = [
    { id: 'javascript', label: 'JavaScript' },
    { id: 'python', label: 'Python' },
    { id: 'java', label: 'Java' },
    { id: 'cpp', label: 'C++' },
];

const BattleWorkspace = () => {
    const { roomCode } = useParams();
    const navigate = useNavigate();
    const location = useLocation();
    const { user } = useAuth();
    const [room, setRoom] = useState(null);
    const [battleId, setBattleId] = useState(null);
    const [battleProblems, setBattleProblems] = useState([]);
    const [battleProblemCount, setBattleProblemCount] = useState(null);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState('');
    const [language, setLanguage] = useState('javascript');
    const [codeDrafts, setCodeDrafts] = useState({});
    const [languageConfig, setLanguageConfig] = useState({ key: '', config: null, error: '' });
    const [editorReady, setEditorReady] = useState(false);
    const [exitConfirmationOpen, setExitConfirmationOpen] = useState(false);
    const [leavingRoom, setLeavingRoom] = useState(false);
    const [exitError, setExitError] = useState('');
    const [selectedProblemsByUser, setSelectedProblemsByUser] = useState({});
    const [battleResult, setBattleResult] = useState(null);
    const [roomCompletionError, setRoomCompletionError] = useState('');
    const [battleStartedAt, setBattleStartedAt] = useState(null);
    const [resultConnection, setResultConnection] = useState({
        status: 'connecting',
        message: ''
    });
    const [executionByPlayerProblem, setExecutionByPlayerProblem] = useState({});
    const executionInFlight = useRef(false);
    const handledResultBattleId = useRef(null);
    const resolvedResultBattleId = useRef(null);
    const navigationStarted = useRef(null);
    const completedRoomBattleId = useRef(null);
    const roomCompletionInFlight = useRef(null);

    useEffect(() => {
        const controller = new AbortController();
        let active = true;
        let loadingStage = 'room';

        const loadBattleRoom = async () => {
            setLoading(true);
            setRoom(null);
            setBattleId(null);
            setBattleStartedAt(null);
            setBattleProblems([]);
            setBattleProblemCount(null);
            setError('');
            if (!/^\d{1,10}$/.test(roomCode || '')) {
                setError('That room ID is not valid.');
                setLoading(false);
                return;
            }

            try {
                const response = await getRoomDetails(roomCode, {
                    signal: controller.signal,
                });
                if (active) {
                    setRoom(response.data);
                }
                loadingStage = 'battle';
                const battle = await getCurrentBattle(roomCode, { signal: controller.signal });
                const confirmedBattleId = location.state?.battleId;
                if (
                    confirmedBattleId != null
                    && String(battle?.battleId) !== String(confirmedBattleId)
                ) {
                    throw new Error('The confirmed battle does not match the battle returned for this room.');
                }
                if (!Array.isArray(battle?.problems)
                    || !Number.isInteger(battle.totalProblems)
                    || battle.problems.length !== battle.totalProblems) {
                    throw new Error('The battle service returned an incomplete problem allocation.');
                }
                loadingStage = 'problems';
                const { problems: publishedProblems } = await getAllPublishedProblems(
                    { signal: controller.signal },
                    { refresh: true }
                );
                const publishedById = new Map(
                    publishedProblems.map((problem) => [String(problem.problemId), problem])
                );
                const allocatedProblems = battle.problems.map(({ problemId, sequenceNumber }) => {
                    const problem = publishedById.get(String(problemId));
                    if (!problem) {
                        throw new Error(`Allocated problem ${problemId} is missing from the published catalog.`);
                    }
                    return {
                        ...problem,
                        id: String(problem.problemId),
                        number: String(sequenceNumber).padStart(2, '0')
                    };
                });
                if (active) {
                    setBattleId(battle.battleId);
                    setBattleStartedAt(battle.startedAt ?? battle.startTime ?? null);
                    setBattleProblemCount(battle.totalProblems);
                    setBattleProblems(allocatedProblems);
                    setError('');
                }
            } catch (requestError) {
                if (active && requestError.code !== 'ERR_CANCELED') {
                    const message = loadingStage === 'room'
                        ? getRoomErrorMessage(requestError)
                        : loadingStage === 'battle'
                            ? getBattleErrorMessage(requestError)
                            : requestError.response
                                ? getProblemErrorMessage(requestError)
                                : requestError.message;
                    setError(message || 'The battle workspace could not be loaded.');
                }
            } finally {
                if (active) setLoading(false);
            }
        };

        loadBattleRoom();
        return () => {
            active = false;
            controller.abort();
        };
    }, [location.state, roomCode]);

    const currentMember = useMemo(
        () => room?.roomMembers?.find(
            (member) => String(member.userId) === String(user?.userId)
        ),
        [room, user?.userId]
    );
    const opposingTeam = currentMember
        ? currentMember.team === 'A' ? 'B' : 'A'
        : null;
    const opponents = opposingTeam
        ? room?.roomMembers?.filter((member) => member.team === opposingTeam) || []
        : [];
    const playerId = user?.userId == null ? '' : String(user.userId);
    const selectionKey = `${roomCode}:${playerId}`;
    const storedSelectedProblemId = selectedProblemsByUser[selectionKey];
    const selectedProblemId = battleProblems.some(
        (problem) => problem.id === storedSelectedProblemId
    )
        ? storedSelectedProblemId
        : battleProblems[0]?.id;
    const selectedProblem = battleProblems.find(
        (problem) => problem.id === selectedProblemId
    ) || battleProblems[0];
    const selectedProblemKey = selectedProblem
        ? `${roomCode}:${playerId}:${selectedProblem.problemId}`
        : '';
    const executionKey = `${selectedProblemKey}:${language}`;
    const execution = executionByPlayerProblem[executionKey]
        || { status: 'idle', mode: null, response: null, error: '' };
    const setExecution = (nextExecution) => {
        setExecutionByPlayerProblem((current) => ({
            ...current,
            [executionKey]: nextExecution
        }));
    };
    const selectProblem = (problemId) => {
        setSelectedProblemsByUser((current) => ({
            ...current,
            [selectionKey]: problemId
        }));
    };
    const languageLabel = LANGUAGES.find((item) => item.id === language)?.label || language;
    const languageConfigKey = selectedProblem
        ? `${selectedProblem.problemId}:${languageLabel}`
        : '';
    const currentLanguageConfig = languageConfig.key === languageConfigKey
        ? languageConfig.config
        : null;
    const languageConfigError = languageConfig.key === languageConfigKey
        ? languageConfig.error
        : '';
    const codeDraftKey = `${selectedProblemKey}:${language}`;
    const code = Object.prototype.hasOwnProperty.call(codeDrafts, codeDraftKey)
        ? codeDrafts[codeDraftKey]
        : currentLanguageConfig?.starterCode || '';
    const battleFinished = ['COMPLETED', 'FINISHED', 'ENDED', 'CLOSED'].includes(
        room?.roomStatus || room?.status
    );
    const battleActive = (room?.roomStatus || room?.status) === 'IN_BATTLE';
    const resultConnectionMessage = battleId == null || (!battleActive && !battleFinished)
        ? ''
        : !localStorage.getItem('token')
            ? 'Sign in again to receive battle results.'
            : resultConnection.message || (
                resultConnection.status === 'connected'
                    ? ''
                    : 'Connecting to battle results…'
            );

    const activeBattleResult = battleResult?.battleId === String(battleId)
        ? battleResult.event
        : null;
    const hasBattleResult = Boolean(activeBattleResult);

    const resetRoomForNextBattle = useCallback(async () => {
        const currentBattleId = String(battleId);
        if (completedRoomBattleId.current === currentBattleId) return true;
        if (roomCompletionInFlight.current) return roomCompletionInFlight.current;

        const completionRequest = completeBattleRoom(roomCode, battleId)
            .then(() => {
                completedRoomBattleId.current = currentBattleId;
                setRoomCompletionError('');
                return true;
            })
            .catch((requestError) => {
                setRoomCompletionError(getRoomErrorMessage(requestError));
                return false;
            })
            .finally(() => {
                roomCompletionInFlight.current = null;
            });
        roomCompletionInFlight.current = completionRequest;
        return completionRequest;
    }, [battleId, roomCode]);

    const returnToLobby = useCallback(async () => {
        const currentBattleId = String(battleId);
        if (navigationStarted.current === currentBattleId) return;
        if (!await resetRoomForNextBattle()) return;
        navigationStarted.current = currentBattleId;
        navigate(`/custom-rooms/${roomCode}`, { replace: true });
    }, [battleId, navigate, resetRoomForNextBattle, roomCode]);

    useEffect(() => {
        if (activeBattleResult) resetRoomForNextBattle();
    }, [activeBattleResult, resetRoomForNextBattle]);

    useEffect(() => {
        if (!hasBattleResult) return undefined;
        const timer = window.setTimeout(returnToLobby, 60_000);
        return () => window.clearTimeout(timer);
    }, [hasBattleResult, returnToLobby]);

    useEffect(() => {
        if (
            activeBattleResult
            || battleId == null
            || (!battleActive && !battleFinished)
        ) {
            return undefined;
        }

        const token = localStorage.getItem('token');
        if (!token) {
            return undefined;
        }

        let active = true;
        let resultSubscription;
        const destination = `/topic/battles/${encodeURIComponent(battleId)}/result`;
        const client = new Client({
            brokerURL: getBattleWebSocketUrl(),
            connectHeaders: { Authorization: `Bearer ${token}` },
            reconnectDelay: 5000,
            heartbeatIncoming: 10000,
            heartbeatOutgoing: 10000,
            onConnect: () => {
                if (!active) return;
                resultSubscription?.unsubscribe();
                resultSubscription = client.subscribe(destination, (frame) => {
                    if (!active || handledResultBattleId.current === String(battleId)) return;

                    let result;
                    try {
                        result = JSON.parse(frame.body);
                    } catch {
                        setResultConnection({
                            status: 'connected',
                            message: 'A battle result message could not be read.'
                        });
                        return;
                    }

                    if (
                        !result
                        || typeof result !== 'object'
                        || String(result.battleId) !== String(battleId)
                    ) {
                        return;
                    }

                    handledResultBattleId.current = String(battleId);
                    setBattleResult({
                        battleId: String(battleId),
                        event: normalizeBattleResult(result)
                    });
                });
                setResultConnection({ status: 'connected', message: '' });
            },
            onWebSocketClose: () => {
                resultSubscription = undefined;
                if (active) {
                    setResultConnection({
                        status: 'reconnecting',
                        message: 'Battle result connection lost. Retrying automatically…'
                    });
                }
            },
            onWebSocketError: () => {
                if (active) {
                    setResultConnection({
                        status: 'reconnecting',
                        message: 'Unable to reach battle results. Retrying automatically…'
                    });
                }
            },
            onStompError: () => {
                if (active) {
                    setResultConnection({
                        status: 'reconnecting',
                        message: 'Battle result connection was rejected. Retrying automatically…'
                    });
                }
            }
        });

        client.activate();
        return () => {
            active = false;
            resultSubscription?.unsubscribe();
            client.deactivate();
        };
    }, [activeBattleResult, battleActive, battleFinished, battleId]);

    useEffect(() => {
        if (battleId == null) return undefined;

        let active = true;
        let requestInFlight = false;
        let timer;
        const controller = new AbortController();
        const checkBattleResult = async () => {
            if (
                requestInFlight
                || resolvedResultBattleId.current === String(battleId)
            ) {
                return;
            }
            requestInFlight = true;
            try {
                const result = await getBattleResults(battleId, { signal: controller.signal });
                if (
                    !active
                    || result?.status !== 'COMPLETED'
                    || String(result.battleId) !== String(battleId)
                ) {
                    return;
                }

                const normalizedResult = normalizeBattleResult(result);
                if (!normalizedResult) return;
                handledResultBattleId.current = String(battleId);
                resolvedResultBattleId.current = String(battleId);
                if (result.startedAt) setBattleStartedAt(result.startedAt);
                setBattleResult({
                    battleId: String(battleId),
                    event: normalizedResult
                });
                window.clearInterval(timer);
            } catch (requestError) {
                if (active && requestError.code !== 'ERR_CANCELED') {
                    setResultConnection({
                        status: 'reconnecting',
                        message: getBattleErrorMessage(requestError)
                    });
                }
            } finally {
                requestInFlight = false;
            }
        };

        checkBattleResult();
        timer = window.setInterval(checkBattleResult, 2000);
        return () => {
            active = false;
            controller.abort();
            window.clearInterval(timer);
        };
    }, [battleId]);

    useEffect(() => {
        if (!selectedProblem?.problemId) return undefined;
        const controller = new AbortController();
        const key = languageConfigKey;
        getProblemLanguageConfig(selectedProblem.problemId, languageLabel, {
            signal: controller.signal
        })
            .then((config) => {
                if (!controller.signal.aborted) {
                    setLanguageConfig({ key, config, error: '' });
                }
            })
            .catch((requestError) => {
                if (!controller.signal.aborted) {
                    setLanguageConfig({
                        key,
                        config: null,
                        error: getJudgeErrorMessage(requestError)
                    });
                }
            });
        return () => controller.abort();
    }, [selectedProblem?.problemId, languageConfigKey, languageLabel]);

    const executeCode = async (mode) => {
        if (executionInFlight.current) return;

        if (mode === 'submit' && !battleId) {
            setExecution({
                status: 'error',
                mode,
                response: null,
                error: 'Battle details are unavailable. Reload the workspace before submitting.'
            });
            return;
        }
        if (!selectedProblem?.problemId) {
            setExecution({
                status: 'error',
                mode,
                response: null,
                error: 'Select an allocated problem before running or submitting.'
            });
            return;
        }
        if (!code.trim()) {
            setExecution({
                status: 'error',
                mode,
                response: null,
                error: 'Enter your solution in the editor before running or submitting.'
            });
            return;
        }
        if (!currentLanguageConfig) {
            if (!languageConfigError) return;
            setExecution({
                status: 'error',
                mode,
                response: null,
                error: languageConfigError
            });
            return;
        }

        executionInFlight.current = true;
        setExecution({ status: mode, mode, response: null, error: '' });
        try {
            const execute = mode === 'run' ? runCode : submitCode;
            const response = await execute({
                problemId: selectedProblem.problemId,
                language: languageLabel,
                sourceCode: code,
                executionMode: mode.toUpperCase(),
                ...(mode === 'submit' ? { battleId } : {})
            });
            setExecution({ status: 'done', mode, response, error: '' });
        } catch (requestError) {
            setExecution({
                status: 'error',
                mode,
                response: null,
                error: getJudgeErrorMessage(requestError)
            });
        } finally {
            executionInFlight.current = false;
        }
    };

    const handleExitRoom = async () => {
        if (!room || leavingRoom) return;

        setLeavingRoom(true);
        setExitError('');
        try {
            await leaveRoom(room.roomCode);
            navigate('/custom-rooms', {
                replace: true,
                state: { roomNotice: 'You left the battle room.' },
            });
        } catch (requestError) {
            setExitError(getRoomErrorMessage(requestError));
            setExitConfirmationOpen(false);
        } finally {
            setLeavingRoom(false);
        }
    };

    if (loading) {
        return (
            <main className="battle-workspace battle-workspace-state" role="status">
                <span className="rooms-spinner" aria-hidden="true" />
                <p>Loading battle workspace…</p>
            </main>
        );
    }

    if (room && room.roomStatus !== 'IN_BATTLE' && !battleFinished) {
        return <Navigate to={`/custom-rooms/${roomCode}`} replace />;
    }

    if (error || !room) {
        return (
            <main className="battle-workspace battle-workspace-state">
                <p className="rooms-error" role="alert">
                    {error || 'Battle room details are unavailable.'}
                </p>
                <Link className="battle-workspace-link" to={`/custom-rooms/${roomCode}`}>
                    Return to room
                </Link>
            </main>
        );
    }

    if (!selectedProblem) {
        return (
            <main className="battle-workspace battle-workspace-state" role="alert">
                <p className="rooms-error">The battle has no allocated problems.</p>
            </main>
        );
    }

    if (activeBattleResult) {
        return (
            <MatchResult
                room={room}
                result={activeBattleResult}
                startedAt={battleStartedAt}
                returnError={roomCompletionError}
                onReturn={returnToLobby}
            />
        );
    }

    if (battleFinished) {
        return (
            <main className="battle-workspace battle-workspace-state">
                <p>The battle has ended, but its result is not available in this session.</p>
                {resultConnectionMessage && (
                    <p className="battle-result-connection" role="status">{resultConnectionMessage}</p>
                )}
                <button className="battle-result-return" type="button" onClick={returnToLobby}>
                    Continue to lobby
                </button>
            </main>
        );
    }

    return (
        <main className="battle-workspace">
            <header className="battle-workspace-header">
                <div className="battle-workspace-brand">
                    <Link
                        className="battle-workspace-back"
                        to={`/custom-rooms/${roomCode}`}
                    >
                        ← Room
                    </Link>
                    <div>
                        <span className="battle-workspace-eyebrow">DSABG / LIVE BATTLE</span>
                        <h1>{room.roomName}</h1>
                    </div>
                </div>
                <div className="battle-workspace-session">
                    <span className="battle-live-indicator"><span /> IN BATTLE</span>
                    <span>ROOM {room.roomCode}</span>
                    <button
                        className="battle-exit-button"
                        type="button"
                        onClick={() => {
                            setExitError('');
                            setExitConfirmationOpen(true);
                        }}
                    >
                        Exit Room
                    </button>
                </div>
            </header>

            {exitError && <p className="battle-exit-error" role="alert">{exitError}</p>}
            {resultConnectionMessage && (
                <p className="battle-result-connection" role="status">
                    {resultConnectionMessage}
                </p>
            )}

            {exitConfirmationOpen && (
                <div className="battle-exit-dialog-backdrop">
                    <section
                        className="battle-exit-dialog"
                        role="dialog"
                        aria-modal="true"
                        aria-labelledby="battle-exit-title"
                        aria-describedby="battle-exit-description"
                    >
                        <h2 id="battle-exit-title">Exit Room?</h2>
                        <p id="battle-exit-description">
                            Leave this battle room? The room service will process your exit.
                        </p>
                        <div className="battle-exit-dialog-actions">
                            <button
                                type="button"
                                disabled={leavingRoom}
                                onClick={() => setExitConfirmationOpen(false)}
                            >
                                Cancel
                            </button>
                            <button
                                className="battle-exit-confirm"
                                type="button"
                                disabled={leavingRoom}
                                onClick={handleExitRoom}
                            >
                                {leavingRoom ? 'Leaving…' : 'Exit Room'}
                            </button>
                        </div>
                    </section>
                </div>
            )}

            <section className="battle-session-strip" aria-label="Battle status">
                <div className="battle-session-stat">
                    <span>STATUS</span>
                    <strong>Battle active</strong>
                </div>
                <div className="battle-session-stat">
                    <span>TIME</span>
                    <strong>Timer unavailable</strong>
                </div>
                <div className="battle-session-stat battle-opponents">
                    <span>
                        {opposingTeam
                            ? `OPPONENT · TEAM ${opposingTeam}`
                            : 'OPPONENT'}
                    </span>
                    <strong>
                        {!currentMember
                            ? 'Your battle seat is not in the room roster'
                            : opponents.length
                                ? opponents.map((member) => member.displayName).join(', ')
                                : 'No opponent assigned'}
                    </strong>
                </div>
            </section>

            <p className="battle-preview-note">
                This battle has {battleProblemCount} allocated problem{battleProblemCount === 1 ? '' : 's'}.
            </p>
            <TeamProblemBoard
                problems={battleProblems}
                selectedProblemId={selectedProblemId}
                currentTeam={currentMember?.team}
                onSelect={selectProblem}
            />

            <div className="battle-workspace-grid">
                <section className="battle-problem-panel" aria-labelledby="problem-title">
                    <div className="battle-panel-heading">
                        <div>
                            <span className="battle-workspace-eyebrow">PROBLEM {selectedProblem.number}</span>
                            <h2 id="problem-title">{selectedProblem.title}</h2>
                        </div>
                        <span className="battle-data-badge">SELECTED</span>
                    </div>
                    <div className="battle-problem-sections">
                        <article className="battle-problem-section battle-problem-description">
                            <h3>Problem</h3>
                            <ProblemMarkdown content={selectedProblem.statementMd} />
                        </article>
                        <article className="battle-problem-section">
                            <h3>Constraints</h3>
                            <ProblemMarkdown content={selectedProblem.constraintsText} />
                        </article>
                        {selectedProblem.examples?.length > 0 && (
                            <article className="battle-problem-section battle-problem-examples">
                                <h3>Examples</h3>
                                {selectedProblem.examples.map((example, index) => (
                                    <div className="battle-problem-example" key={example.exampleId ?? `${selectedProblem.id}-example-${index}`}>
                                        <p><strong>Input:</strong> <code>{example.inputData}</code></p>
                                        <p><strong>Output:</strong> <code>{example.expectedOutput}</code></p>
                                        {example.explanation && <p><strong>Explanation:</strong> {example.explanation}</p>}
                                    </div>
                                ))}
                            </article>
                        )}
                    </div>
                </section>

                <section className="battle-coding-panel" aria-label="Code editor and output">
                    <div className="battle-editor-toolbar">
                        <label htmlFor="battle-language">Language</label>
                        <select
                            id="battle-language"
                            value={language}
                            onChange={(event) => setLanguage(event.target.value)}
                        >
                            {LANGUAGES.map((item) => (
                                <option key={item.id} value={item.id}>{item.label}</option>
                            ))}
                        </select>
                        <span className="battle-editor-problem-context" title={selectedProblem.title}>
                            Editing: {selectedProblem.title}
                        </span>
                        <span className="battle-draft-label">Unsaved local draft</span>
                    </div>
                    <div className="battle-editor-container">
                        <Editor
                            key={codeDraftKey}
                            height="100%"
                            language={language}
                            theme="vs"
                            value={code}
                            onChange={(value) => {
                                const nextCode = value ?? '';
                                setCodeDrafts((current) => ({
                                    ...current,
                                    [codeDraftKey]: nextCode
                                }));
                            }}
                            onMount={() => setEditorReady(true)}
                            loading={<div className="battle-editor-loading">Loading editor…</div>}
                            options={{
                                ariaLabel: 'Battle code editor',
                                automaticLayout: true,
                                fontSize: 14,
                                minimap: { enabled: false },
                                scrollBeyondLastLine: false,
                                wordWrap: 'on',
                            }}
                        />
                    </div>
                    <div className="battle-editor-actions">
                        {!editorReady && <span>Preparing editor…</span>}
                        <button
                            type="button"
                            onClick={() => executeCode('run')}
                            disabled={execution.status === 'run' || execution.status === 'submit'}
                            aria-busy={execution.status === 'run'}
                            title={languageConfigError || 'Run against public test cases'}
                        >
                            {execution.status === 'run' ? 'Running…' : 'Run Code'}
                        </button>
                        <button
                            className="battle-submit-button"
                            type="button"
                            onClick={() => executeCode('submit')}
                            disabled={execution.status === 'run' || execution.status === 'submit'}
                            aria-busy={execution.status === 'submit'}
                            title={languageConfigError || 'Submit against all applicable test cases'}
                        >
                            {execution.status === 'submit' ? 'Submitting…' : 'Submit Solution'}
                        </button>
                    </div>
                    <section className="battle-output-panel" aria-live="polite">
                        <div className="battle-output-heading">
                            <h2>Test cases &amp; output</h2>
                            <span>
                                {execution.status === 'done'
                                    ? execution.response?.verdict || 'COMPLETED'
                                    : execution.status === 'error'
                                        ? 'ERROR'
                                        : execution.status === 'run' || execution.status === 'submit'
                                            ? 'RUNNING'
                                            : 'NOT RUN'}
                            </span>
                        </div>
                        {execution.error && <p className="battle-execution-error" role="alert">{execution.error}</p>}
                        {(execution.status === 'run' || execution.status === 'submit') && (
                            <p className="battle-execution-notice" role="status">
                                {execution.status === 'run'
                                    ? 'Running public test cases…'
                                    : 'Submitting against all applicable test cases…'}
                            </p>
                        )}
                        {execution.response ? (
                            <>
                                <div className="battle-execution-summary">
                                    <strong>{execution.response.verdict}</strong>
                                    <span>
                                        {execution.response.passedTestCases} / {execution.response.totalTestCases} passed
                                    </span>
                                    {execution.response.executionTime != null && (
                                        <span>{execution.response.executionTime} s</span>
                                    )}
                                    {execution.response.memory != null && (
                                        <span>{execution.response.memory} KB</span>
                                    )}
                                </div>
                                {execution.mode === 'run' && (
                                    <div className="battle-test-case-list">
                                        {(execution.response.testCaseResults || []).map((testCase, index) => (
                                            <article
                                                className={`battle-test-case${testCase.passed ? ' is-passed' : ' is-failed'}`}
                                                key={testCase.testCaseId ?? index}
                                            >
                                                <header>
                                                    <strong>Test case {index + 1}</strong>
                                                    <span>{testCase.status || (testCase.passed ? 'Accepted' : 'Failed')}</span>
                                                </header>
                                                {testCase.expectedOutput != null && (
                                                    <div>
                                                        <h3>Expected output</h3>
                                                        <pre>{testCase.expectedOutput}</pre>
                                                    </div>
                                                )}
                                                {testCase.actualOutput != null && (
                                                    <div>
                                                        <h3>{testCase.status === 'Compilation Error' ? 'Compiler output' : 'Actual output'}</h3>
                                                        <pre>{testCase.actualOutput}</pre>
                                                    </div>
                                                )}
                                            </article>
                                        ))}
                                    </div>
                                )}
                            </>
                        ) : execution.status === 'idle' ? (
                            <p>
                                {languageConfigError || (currentLanguageConfig
                                    ? 'Run checks public test cases. Submit checks all applicable test cases.'
                                    : `Loading ${languageLabel} configuration for ${selectedProblem.title}…`)}
                            </p>
                        ) : null}
                    </section>
                </section>
            </div>
        </main>
    );
};

export default BattleWorkspace;
