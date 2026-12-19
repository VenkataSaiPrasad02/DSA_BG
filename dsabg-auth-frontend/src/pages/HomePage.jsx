import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import Header from '../components/layout/Header';
import { getPendingFriendRequests } from '../services/friendsService';
import '../styles/HomePage.css';

const LEFT_LINKS = [
    { to: '/practice', label: 'Practice', icon: '⌘' },
    { to: '/problems', label: 'Problems', icon: '≡' },
    { to: '/battles', label: 'Battles', icon: '⚔' },
    { to: '/matchmaking', label: 'Matchmaking', icon: '↗' },
];

const RIGHT_LINKS = [
    { to: '/custom-rooms', label: 'Custom Rooms', icon: '▤' },
    { to: '/friends', label: 'Find Players', icon: '+' },
    { to: '/friends/list', label: 'Friends', icon: '◎' },
    { to: '/profile', label: 'Profile', icon: '◉' },
    { label: 'Leaderboard', icon: '↗', comingSoon: true },
];

const FeatureLinks = ({ items, label, pendingFriendRequests = 0 }) => (
    <nav className="home-feature-nav" aria-label={label}>
        {items.map(({ to, label: itemLabel, icon, comingSoon }) => (
            comingSoon ? (
                <span className="home-feature-link home-feature-link--coming-soon" key={itemLabel}>
                    <span className="home-feature-icon" aria-hidden="true">{icon}</span>
                    <span>{itemLabel}</span>
                    <span className="home-feature-status">Coming soon</span>
                </span>
            ) : (
                <Link
                    className={`home-feature-link${
                        itemLabel === 'Find Players' && pendingFriendRequests > 0
                            ? ' home-feature-link--has-requests'
                            : ''
                    }`}
                    to={to}
                    key={to}
                >
                    <span className="home-feature-icon" aria-hidden="true">{icon}</span>
                    <span>{itemLabel}</span>
                    {itemLabel === 'Find Players' && pendingFriendRequests > 0 && (
                        <span
                            className="home-feature-notification"
                            aria-label={`${pendingFriendRequests} pending friend requests`}
                        >
                            <span aria-hidden="true" />
                            <span className="home-feature-notification-label">Friend Requests</span>
                            <strong>{pendingFriendRequests}</strong>
                        </span>
                    )}
                    <span className="home-feature-arrow" aria-hidden="true">→</span>
                </Link>
            )
        ))}
    </nav>
);

const HomePage = () => {
    const [pendingFriendRequests, setPendingFriendRequests] = useState(0);

    useEffect(() => {
        let active = true;

        const loadPendingRequests = async () => {
            try {
                const requests = await getPendingFriendRequests();
                if (active) {
                    setPendingFriendRequests(Array.isArray(requests) ? requests.length : 0);
                }
            } catch {
                if (active) setPendingFriendRequests(0);
            }
        };

        loadPendingRequests();
        const intervalId = window.setInterval(loadPendingRequests, 30000);

        const handleVisibilityChange = () => {
            if (document.visibilityState === 'visible') loadPendingRequests();
        };
        document.addEventListener('visibilitychange', handleVisibilityChange);

        return () => {
            active = false;
            window.clearInterval(intervalId);
            document.removeEventListener('visibilitychange', handleVisibilityChange);
        };
    }, []);

    return (
        <div className="home-page">
            <Header />
            <main className="public-home-main" id="main-content">
                <div className="home-layout">
                    <FeatureLinks items={LEFT_LINKS} label="Practice and competition" />

                    <section className="home-hero" aria-labelledby="home-title">
                    <svg
                        className="home-hero-emblem"
                        viewBox="0 0 400 400"
                        fill="none"
                        aria-hidden="true"
                    >
                        <g stroke="currentColor" strokeLinecap="round" strokeLinejoin="round">
                            <path d="M92 76 292 276l26 26-38-10L80 92 70 54l22 22Z" />
                            <path d="m308 76-200 200-26 26 38-10L320 92l10-38-22 22Z" />
                            <path d="m68 92 34-34M298 322l28-28M332 92l-34-34M102 322l-28-28" />
                            <path d="m68 64 28 28M304 292l28 28M332 64l-28 28M96 292l-28 28" />
                        </g>
                    </svg>

                    <div className="home-hero-content">
                        <h1 id="home-title">DSABG</h1>
                        <p className="home-hero-subtitle">Data Structures and Algorithms Battle Grounds</p>
                        <p className="home-hero-tagline">Practice <span aria-hidden="true">•</span> Compete <span aria-hidden="true">•</span> Improve</p>

                        <nav className="home-hero-actions" aria-label="Get started">
                            <Link className="home-action home-action--primary" to="/practice">
                                Start Practice
                            </Link>
                            <Link className="home-action" to="/matchmaking">
                                Find Match
                            </Link>
                            <Link className="home-action" to="/custom-rooms">
                                Create Room
                            </Link>
                        </nav>
                    </div>
                    </section>

                    <FeatureLinks
                        items={RIGHT_LINKS}
                        label="Rooms and players"
                        pendingFriendRequests={pendingFriendRequests}
                    />
                </div>
            </main>
        </div>
    );
};

export default HomePage;
