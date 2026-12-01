import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { getMyProfile } from '../services/profileService';
import {
    getMatchmakingErrorMessage,
    getMatchmakingStatus,
    joinMatchmakingQueue,
    leaveMatchmakingQueue,
    subscribeToMatchmaking,
} from '../services/matchmakingService';
import '../styles/Matchmaking.css';

const Matchmaking = () => {
    const { user } = useAuth();
    const navigate = useNavigate();
    const [profile, setProfile] = useState(null);
    const [queueStatus, setQueueStatus] = useState('NOT_QUEUED');
    const [message, setMessage] = useState('');
    const [battle, setBattle] = useState(null);
    const [loading, setLoading] = useState(true);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState('');

    useEffect(() => {
        if (queueStatus === 'MATCHED' && battle?.battleId != null) {
            navigate(`/matchmaking/battle/${encodeURIComponent(battle.battleId)}`, {
                replace: true,
            });
        }
    }, [battle, navigate, queueStatus]);

    useEffect(() => {
        let active = true;
        const controller = new AbortController();

        Promise.allSettled([
            getMyProfile(),
            user?.userId
                ? getMatchmakingStatus(user.userId, { signal: controller.signal })
                : Promise.reject(new Error('Your account could not be identified.')),
        ]).then(([profileResult, statusResult]) => {
            if (!active) return;

            if (profileResult.status === 'fulfilled') {
                setProfile(profileResult.value);
            } else {
                setError(getMatchmakingErrorMessage(profileResult.reason));
            }

            if (statusResult.status === 'fulfilled') {
                const current = statusResult.value.data;
                setQueueStatus(current.status);
                setMessage(current.message || '');
                setBattle(current.battle || null);
            } else if (statusResult.reason?.code !== 'ERR_CANCELED') {
                setError(getMatchmakingErrorMessage(statusResult.reason));
            }

            setLoading(false);
        });

        return () => {
            active = false;
            controller.abort();
        };
    }, [user?.userId]);

    useEffect(() => {
        if (queueStatus !== 'QUEUED' || !user?.userId) return undefined;

        const controller = new AbortController();
        subscribeToMatchmaking(user.userId, {
            signal: controller.signal,
            onMatch: (update) => {
                setQueueStatus(update.status);
                setMessage(update.message || '');
                setBattle(update.battle || null);
                setError('');
            },
            onError: (requestError) => {
                setError(getMatchmakingErrorMessage(requestError));
            },
        });
        return () => {
            controller.abort();
        };
    }, [queueStatus, user?.userId]);

    const handleFindMatch = async () => {
        if (!user?.userId || !Number.isInteger(profile?.level) || busy) return;

        setBusy(true);
        setError('');
        try {
            const response = await joinMatchmakingQueue(user.userId, profile.level);
            setQueueStatus(response.data.status);
            setMessage(response.data.message || '');
            setBattle(response.data.battle || null);
        } catch (requestError) {
            setError(getMatchmakingErrorMessage(requestError));
        } finally {
            setBusy(false);
        }
    };

    const handleCancel = async () => {
        if (!user?.userId || busy) return;

        setBusy(true);
        setError('');
        try {
            await leaveMatchmakingQueue(user.userId);
            setQueueStatus('NOT_QUEUED');
            setBattle(null);
            setMessage('You left the matchmaking queue.');
        } catch (requestError) {
            setError(getMatchmakingErrorMessage(requestError));
        } finally {
            setBusy(false);
        }
    };

    return (
        <main className="matchmaking-page">
            <Link className="matchmaking-back-link" to="/dashboard">
                <span aria-hidden="true">←</span> Back to dashboard
            </Link>

            <section className="matchmaking-card">
                <span className="matchmaking-eyebrow">1V1 MATCHMAKING</span>
                <h1>Find your opponent</h1>
                <p className="matchmaking-intro">
                    Join the queue to be paired with another available player.
                </p>

                <div className="matchmaking-player">
                    <span className="matchmaking-player-icon" aria-hidden="true">⚔</span>
                    <div>
                        <strong>{profile?.displayName || user?.userName || 'You'}</strong>
                        <span>{loading ? 'Loading your profile…' : `Level ${profile?.level ?? '—'}`}</span>
                    </div>
                </div>

                <div className={`matchmaking-status matchmaking-status--${queueStatus.toLowerCase()}`} role="status" aria-live="polite">
                    <span className="matchmaking-status-dot" aria-hidden="true" />
                    <div>
                        <strong>{queueStatus === 'QUEUED'
                            ? 'Searching for an opponent'
                            : queueStatus === 'MATCHED'
                                ? 'Match found'
                                : 'Not in queue'}</strong>
                        <p>{message || (queueStatus === 'QUEUED'
                            ? 'Keep this page open or check back later.'
                            : 'Find a match when you’re ready.')}</p>
                    </div>
                </div>

                {error && <p className="matchmaking-error" role="alert">{error}</p>}

                {battle && (
                    <div className="matchmaking-battle" aria-live="polite">
                        <span>Battle ID</span>
                        <strong>{battle.battleId}</strong>
                        <span>{battle.totalProblems} problems · {battle.status}</span>
                    </div>
                )}

                <div className="matchmaking-actions">
                    {queueStatus === 'QUEUED' ? (
                        <button
                            className="matchmaking-secondary-button"
                            type="button"
                            onClick={handleCancel}
                            disabled={busy}
                        >
                            {busy ? 'Please wait…' : 'Cancel search'}
                        </button>
                    ) : queueStatus !== 'MATCHED' ? (
                        <button
                            className="matchmaking-primary-button"
                            type="button"
                            onClick={handleFindMatch}
                            disabled={loading || !Number.isInteger(profile?.level) || busy}
                        >
                            {busy ? 'Joining queue…' : 'Find Match'}
                        </button>
                    ) : null}
                </div>
                <p className="matchmaking-test-note">
                    Keep this page open while searching. Another player in the queue is needed to form a match.
                </p>
            </section>
        </main>
    );
};

export default Matchmaking;
