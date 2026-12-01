import { Outlet } from 'react-router-dom';
import Header from './Header';
import '../../styles/DashboardLayout.css';

/**
 * Minimal shell for authenticated pages. The public homepage owns its
 * navigation layout; inner routes render only their selected page here.
 */
const DashboardLayout = () => {
    return (
        <div className="dashboard-layout">
            <Header />
            <div className="dashboard-body">
                <main className="dashboard-main" id="main-content">
                    <Outlet />
                </main>
            </div>
        </div>
    );
};

export default DashboardLayout;
