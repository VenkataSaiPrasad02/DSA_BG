import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../../context/AuthContext';
import '../../styles/Header.css';

/**
 * Application header — shown inside the Dashboard layout.
 * Displays the app name and the logged-in user's email with a logout button.
 */
const Header = () => {
    const { user, logout } = useAuth();
    const navigate = useNavigate();

    const handleLogout = () => {
        logout();
        navigate('/login', { replace: true });
    };

    return (
        <header className="header">
            <Link to="/" className="header-brand" aria-label="DSABG home">
                <span className="header-brand-icon" aria-hidden="true">⚔</span>
                <span className="header-brand-name">DSABG<span> / ARENA</span></span>
            </Link>

            <div className="header-user">
                {(user?.userName || user?.email) && (
                    <span className="header-user-email" title={user.userName || user.email}>
                        {user.userName || user.email}
                    </span>
                )}
                {user ? (
                    <button
                        type="button"
                        className="header-logout-btn"
                        onClick={handleLogout}
                        aria-label="Log out"
                    >
                        Logout
                    </button>
                ) : (
                    <Link className="header-logout-btn" to="/login">Sign in</Link>
                )}
            </div>
        </header>
    );
};

export default Header;
