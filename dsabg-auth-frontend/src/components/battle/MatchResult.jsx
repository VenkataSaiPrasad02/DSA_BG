const formatCount = (value) =>
    Number.isFinite(value) ? value : 'Not reported';

const formatTime = (value) => {
    if (typeof value !== 'string' && typeof value !== 'number') return null;
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? null : date.toLocaleString();
};

const formatDuration = (startedAt, endedAt) => {
    const start = typeof startedAt === 'string' || typeof startedAt === 'number'
        ? new Date(startedAt).getTime()
        : NaN;
    const end = typeof endedAt === 'string' || typeof endedAt === 'number'
        ? new Date(endedAt).getTime()
        : NaN;
    if (!Number.isFinite(start) || !Number.isFinite(end) || end < start) return null;

    const totalSeconds = Math.floor((end - start) / 1000);
    const minutes = Math.floor(totalSeconds / 60);
    const seconds = totalSeconds % 60;
    return minutes ? `${minutes}m ${seconds}s` : `${seconds}s`;
};

const formatMvpValue = (value) => {
    if (typeof value === 'string' || typeof value === 'number' || typeof value === 'boolean') {
        return String(value);
    }
    return '';
};

const MatchResult = ({ room, result, startedAt, returnError, onReturn }) => {
    const winner = result.winningTeam === 'TEAM_A' || result.winningTeam === 'A'
        ? 'Team A'
        : result.winningTeam === 'TEAM_B' || result.winningTeam === 'B'
            ? 'Team B'
            : 'Not reported';
    const mvpDetails = result.mvp && typeof result.mvp === 'object' && !Array.isArray(result.mvp)
        ? Object.entries(result.mvp)
            .map(([key, value]) => [key, formatMvpValue(value)])
            .filter(([, value]) => value)
        : typeof result.mvp === 'string' && result.mvp.trim()
            ? [['MVP', result.mvp]]
            : [];
    const endedAt = formatTime(result.endedAt);
    const duration = formatDuration(startedAt, result.endedAt);

    return (
        <main className="battle-result-page">
            <header className="battle-result-topbar">
                <div>
                    <span className="battle-workspace-eyebrow">DSABG / MATCH COMPLETE</span>
                    <h1>{room.roomName}</h1>
                </div>
                <span className="battle-result-room">ROOM {room.roomCode}</span>
            </header>

            <section className="battle-result-hero">
                <span className="battle-result-confetti" aria-hidden="true">✦</span>
                <span className="battle-result-eyebrow">FINAL WHISTLE</span>
                <h2>MATCH COMPLETE</h2>
                <p>Winning team: <strong>{winner}</strong></p>
                <div className="battle-result-score">
                    <span>{formatCount(result.teamASolved)}</span>
                    <span className="battle-result-score-divider">—</span>
                    <span>{formatCount(result.teamBSolved)}</span>
                </div>
                <div className="battle-result-score-labels">
                    <span>Team A · Problems solved</span>
                    <span>Team B · Problems solved</span>
                </div>
            </section>

            <section className="battle-result-summary" aria-labelledby="battle-result-summary-heading">
                <h2 id="battle-result-summary-heading">Match summary</h2>
                <dl>
                    <div><dt>Team A solved</dt><dd>{formatCount(result.teamASolved)}</dd></div>
                    <div><dt>Team B solved</dt><dd>{formatCount(result.teamBSolved)}</dd></div>
                    <div><dt>Winning team</dt><dd>{winner}</dd></div>
                    {endedAt && <div><dt>Completed</dt><dd>{endedAt}</dd></div>}
                    {duration && <div><dt>Duration</dt><dd>{duration}</dd></div>}
                </dl>
            </section>
            <section className="battle-result-summary" aria-labelledby="battle-result-mvp-heading">
                <h2 id="battle-result-mvp-heading">MVP</h2>
                {mvpDetails.length
                    ? (
                        <dl>
                            {mvpDetails.map(([key, value]) => (
                                <div key={key}>
                                    <dt>{key.replaceAll(/([a-z])([A-Z])/g, '$1 $2')}</dt>
                                    <dd>{value}</dd>
                                </div>
                            ))}
                        </dl>
                    )
                    : <p className="battle-result-mvp-empty">MVP details are not available.</p>}
            </section>
            <p className="battle-result-auto-return">Returning to the room automatically in 60 seconds.</p>
            {returnError && <p className="battle-result-mvp-empty" role="alert">{returnError}</p>}
            <button className="battle-result-return" type="button" onClick={onReturn}>
                Continue to room
            </button>
        </main>
    );
};

export default MatchResult;
