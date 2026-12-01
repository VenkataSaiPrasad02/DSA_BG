import { useEffect, useRef, useState } from 'react';
import Editor, { loader } from '@monaco-editor/react';
import * as monaco from 'monaco-editor';
import { Client } from '@stomp/stompjs';
import { Link, useParams } from 'react-router-dom';
import { getAllPublishedProblems, getProblemErrorMessage } from '../services/problemService';
import {
    getBattleErrorMessage,
    getBattleProblems,
    getBattleResults,
    getBattleWebSocketUrl,
} from '../services/battleService';
import {
    getJudgeErrorMessage,
    getProblemLanguageConfig,
    runCode,
    submitCode,
} from '../services/judgeService';
import TeamProblemBoard from '../components/battle/TeamProblemBoard';
import ProblemMarkdown from '../components/problems/ProblemMarkdown';
import '../styles/BattleWorkspace.css';
import '../styles/BattleArena.css';

loader.config({ monaco });

const LANGUAGES = [
    { id: 'javascript', label: 'JavaScript' },
    { id: 'python', label: 'Python' },
    { id: 'java', label: 'Java' },
    { id: 'cpp', label: 'C++' },
];

const MatchmakingBattleWorkspace = () => {
    const { battleId } = useParams();
    const [battleProblems, setBattleProblems] = useState([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState('');
    const [battleProgress, setBattleProgress] = useState(null);
    const [battleResult, setBattleResult] = useState(null);
    const [resultError, setResultError] = useState('');
    const [resultConnection, setResultConnection] = useState(() =>
        localStorage.getItem('token') ? 'connecting' : 'Sign in again to receive live battle results.'
    );
    const [language, setLanguage] = useState('javascript');
    const [languageConfig, setLanguageConfig] = useState({ key: '', config: null, error: '' });
    const [selectedProblemId, setSelectedProblemId] = useState('');
    const [codeDrafts, setCodeDrafts] = useState({});
    const [execution, setExecution] = useState({
        status: 'idle',
        mode: null,
        response: null,
        error: '',
    });
    const [editorReady, setEditorReady] = useState(false);
    const executionInFlight = useRef(false);
    const refreshBattleStatusRef = useRef(null);

    useEffect(() => {
        const controller = new AbortController();
        let active = true;

        const loadBattle = async () => {
            setLoading(true);
            setError('');

            if (!/^\d{1,20}$/.test(battleId || '')) {
                setError('That battle ID is not valid.');
                setLoading(false);
                return;
            }

            try {
                const [allocations, { problems: publishedProblems }] = await Promise.all([
                    getBattleProblems(battleId, { signal: controller.signal }),
                    getAllPublishedProblems(
                        { signal: controller.signal },
                        { refresh: true }
                    ),
                ]);
                if (!Array.isArray(allocations) || allocations.length === 0) {
                    throw new Error('The battle has no allocated problems.');
                }

                const publishedById = new Map(
                    publishedProblems.map((problem) => [
                        String(problem.problemId),
                        problem,
                    ])
                );
                const resolvedProblems = allocations.map(({ problemId, sequenceNumber }) => {
                    const problem = publishedById.get(String(problemId));
                    if (!problem) {
                        throw new Error(`Allocated problem ${problemId} is missing from the published catalog.`);
                    }
                    return {
                        ...problem,
                        id: String(problem.problemId),
                        number: String(sequenceNumber).padStart(2, '0'),
                    };
                });

                if (active) {
                    setBattleProblems(resolvedProblems);
                    setSelectedProblemId(resolvedProblems[0].id);
                }
            } catch (requestError) {
                if (active && requestError.code !== 'ERR_CANCELED') {
                    setError(requestError.response
                        ? getBattleErrorMessage(requestError)
                        : requestError.message || getProblemErrorMessage(requestError));
                }
            } finally {
                if (active) setLoading(false);
            }
        };

        loadBattle();
        return () => {
            active = false;
            controller.abort();
        };
    }, [battleId]);

    useEffect(() => {
        if (!battleId) return undefined;
        let active = true;
        let requestInFlight = false;
        let resultSubscription;

        const checkResultOnce = async () => {
            if (requestInFlight || !active) return;
            requestInFlight = true;
            try {
                const result = await getBattleResults(battleId);
                if (!active || !result || String(result.battleId) !== String(battleId)) return;
                setBattleProgress(result);
                setResultError('');
                setResultConnection('connected');
                if (result.status === 'COMPLETED') setBattleResult(result);
            } catch (requestError) {
                if (active) setResultError(getBattleErrorMessage(requestError));
            } finally {
                requestInFlight = false;
            }
        };

        refreshBattleStatusRef.current = checkResultOnce;
        checkResultOnce();

        const token = localStorage.getItem('token');
        if (!token) {
            return () => {
                active = false;
                refreshBattleStatusRef.current = null;
            };
        }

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
                    if (!active) return;
                    try {
                        const event = JSON.parse(frame.body);
                        if (String(event?.battleId) === String(battleId)) checkResultOnce();
                    } catch {
                        setResultError('A battle result message could not be read.');
                    }
                });
                checkResultOnce();
            },
            onWebSocketClose: () => {
                resultSubscription = undefined;
                if (active) setResultConnection('reconnecting');
            },
            onWebSocketError: () => {
                if (active) setResultConnection('reconnecting');
            },
            onStompError: () => {
                if (active) setResultConnection('reconnecting');
            },
        });

        client.activate();
        return () => {
            active = false;
            resultSubscription?.unsubscribe();
            client.deactivate();
            refreshBattleStatusRef.current = null;
        };
    }, [battleId]);

    const selectedProblem = battleProblems.find(
        (problem) => problem.id === selectedProblemId
    ) || battleProblems[0];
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
    const codeDraftKey = selectedProblem
        ? `${battleId}:${selectedProblem.problemId}:${language}`
        : '';
    const code = Object.prototype.hasOwnProperty.call(codeDrafts, codeDraftKey)
        ? codeDrafts[codeDraftKey]
        : currentLanguageConfig?.starterCode || '';

    useEffect(() => {
        if (!selectedProblem?.problemId) return undefined;
        const controller = new AbortController();
        const key = languageConfigKey;

        getProblemLanguageConfig(selectedProblem.problemId, languageLabel, {
            signal: controller.signal,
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
                        error: getJudgeErrorMessage(requestError),
                    });
                }
            });

        return () => controller.abort();
    }, [languageConfigKey, languageLabel, selectedProblem?.problemId]);

    const executeCode = async (mode) => {
        if (executionInFlight.current) return;
        if (!selectedProblem?.problemId || !code.trim() || !currentLanguageConfig) {
            setExecution({
                status: 'error',
                mode,
                response: null,
                error: !selectedProblem?.problemId
                    ? 'Select an allocated problem before running or submitting.'
                    : !code.trim()
                        ? 'Enter your solution in the editor before running or submitting.'
                        : languageConfigError || `Loading ${languageLabel} configuration…`,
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
                ...(mode === 'submit' ? { battleId: Number(battleId) } : {}),
            });
            setExecution({ status: 'done', mode, response, error: '' });
            if (mode === 'submit' && response.verdict === 'Accepted') {
                refreshBattleStatusRef.current?.();
            }
        } catch (requestError) {
            setExecution({
                status: 'error',
                mode,
                response: null,
                error: getJudgeErrorMessage(requestError),
            });
        } finally {
            executionInFlight.current = false;
        }
    };

    if (loading) {
        return (
            <main className="battle-workspace battle-workspace-state" role="status">
                <span className="rooms-spinner" aria-hidden="true" />
                <p>Loading your 1v1 battle…</p>
            </main>
        );
    }

    if (error || !selectedProblem) {
        return (
            <main className="battle-workspace battle-workspace-state">
                <p className="rooms-error" role="alert">
                    {error || 'The battle has no allocated problems.'}
                </p>
                <Link className="battle-workspace-link" to="/matchmaking">
                    Return to matchmaking
                </Link>
            </main>
        );
    }

    if (battleResult) {
        const teamA = battleResult.teamResults?.find(
            (team) => team.team === 'A' || team.team === 'TEAM_A'
        );
        const teamB = battleResult.teamResults?.find(
            (team) => team.team === 'B' || team.team === 'TEAM_B'
        );
        const winner = battleResult.winningTeam === 'TEAM_A' || battleResult.winningTeam === 'A'
            ? 'Player A'
            : battleResult.winningTeam === 'TEAM_B' || battleResult.winningTeam === 'B'
                ? 'Player B'
                : 'Not reported';
        return (
            <main className="battle-workspace battle-workspace-state">
                <span className="battle-workspace-eyebrow">DSABG / 1V1 COMPLETE</span>
                <h1>{winner === 'Not reported' ? 'Battle complete' : `${winner} wins!`}</h1>
                <p>Final results</p>
                <p>
                    Player A: {teamA?.solvedProblems ?? 0} / {teamA?.totalProblems ?? battleProblems.length} solved
                    {' · '}
                    Player B: {teamB?.solvedProblems ?? 0} / {teamB?.totalProblems ?? battleProblems.length} solved
                </p>
                {battleResult.endedAt && (
                    <p>Completed {new Date(battleResult.endedAt).toLocaleString()}</p>
                )}
                <Link className="battle-workspace-link" to="/matchmaking">
                    Back to matchmaking
                </Link>
            </main>
        );
    }

    return (
        <main className="battle-workspace">
            <header className="battle-workspace-header">
                <div className="battle-workspace-brand">
                    <Link className="battle-workspace-back" to="/matchmaking">
                        ← Matchmaking
                    </Link>
                    <div>
                        <span className="battle-workspace-eyebrow">DSABG / 1V1 LIVE BATTLE</span>
                        <h1>Battle #{battleId}</h1>
                    </div>
                </div>
                <div className="battle-workspace-session">
                    <span className="battle-live-indicator"><span /> IN BATTLE</span>
                    <span>{battleProblems.length} problems</span>
                </div>
            </header>

            {resultError && (
                <p className="battle-result-connection" role="status">
                    Could not refresh battle status: {resultError}
                </p>
            )}
            {resultConnection !== 'connected' && (
                <p className="battle-result-connection" role="status">
                    {resultConnection}
                </p>
            )}

            <section className="battle-session-strip" aria-label="Battle status">
                <div className="battle-session-stat">
                    <span>STATUS</span>
                    <strong>Battle active</strong>
                </div>
                <div className="battle-session-stat">
                    <span>MODE</span>
                    <strong>1 vs 1</strong>
                </div>
                <div className="battle-session-stat battle-opponents">
                    <span>HOW TO WIN</span>
                    <strong>Be the first player to solve every allocated problem.</strong>
                </div>
            </section>

            <p className="battle-preview-note">
                Both players receive the same problems. Submit accepted solutions to score for your team.
            </p>
            <TeamProblemBoard
                problems={battleProblems}
                selectedProblemId={selectedProblem.id}
                currentTeam={null}
                progress={{
                    A: (battleProgress?.teamResults || [])
                        .find((team) => team.team === 'A' || team.team === 'TEAM_A')
                        ?.solvedProblemIds?.map(String) || [],
                    B: (battleProgress?.teamResults || [])
                        .find((team) => team.team === 'B' || team.team === 'TEAM_B')
                        ?.solvedProblemIds?.map(String) || [],
                }}
                onSelect={(problemId) => {
                    setSelectedProblemId(problemId);
                    setExecution({ status: 'idle', mode: null, response: null, error: '' });
                }}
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
                                    <div
                                        className="battle-problem-example"
                                        key={example.exampleId ?? `${selectedProblem.id}-example-${index}`}
                                    >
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
                        <label htmlFor="matchmaking-language">Language</label>
                        <select
                            id="matchmaking-language"
                            value={language}
                            onChange={(event) => {
                                setLanguage(event.target.value);
                                setExecution({ status: 'idle', mode: null, response: null, error: '' });
                            }}
                        >
                            {LANGUAGES.map((item) => (
                                <option key={item.id} value={item.id}>{item.label}</option>
                            ))}
                        </select>
                        <span className="battle-editor-problem-context" title={selectedProblem.title}>
                            Editing: {selectedProblem.title}
                        </span>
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
                                    [codeDraftKey]: nextCode,
                                }));
                            }}
                            onMount={() => setEditorReady(true)}
                            loading={<div className="battle-editor-loading">Loading editor…</div>}
                            options={{
                                ariaLabel: '1v1 battle code editor',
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
                        >
                            {execution.status === 'run' ? 'Running…' : 'Run Code'}
                        </button>
                        <button
                            className="battle-submit-button"
                            type="button"
                            onClick={() => executeCode('submit')}
                            disabled={execution.status === 'run' || execution.status === 'submit'}
                        >
                            {execution.status === 'submit' ? 'Submitting…' : 'Submit Solution'}
                        </button>
                    </div>
                    <section className="battle-output-panel" aria-live="polite">
                        <div className="battle-output-heading">
                            <h2>Test cases &amp; output</h2>
                            <span>{execution.response?.verdict || (execution.error ? 'ERROR' : 'NOT RUN')}</span>
                        </div>
                        {execution.error && <p className="battle-execution-error" role="alert">{execution.error}</p>}
                        {execution.response && (
                            <div className="battle-execution-summary">
                                <strong>{execution.response.verdict}</strong>
                                <span>{execution.response.passedTestCases} / {execution.response.totalTestCases} passed</span>
                            </div>
                        )}
                        {execution.response && execution.mode === 'run' && (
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
                    </section>
                </section>
            </div>
        </main>
    );
};

export default MatchmakingBattleWorkspace;
