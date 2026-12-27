import { useTranslation } from 'react-i18next';
import { Link, useLocation, useNavigate } from 'react-router-dom';

import LanguageSelector from '@/components/common/LanguageSelector/LanguageSelector';
import Button from '@/components/ui/Button.tsx';
import { useInstance } from '@/hooks/use-instance';
import UserMenu from '@/layouts/default/UserMenu.tsx';
import authService from '@/services/auth/auth.service.ts';
import { useStore } from '@/store/store';

function Header() {
    const { t } = useTranslation();
    const navigate = useNavigate();
    const location = useLocation();
    const { isAuthenticated } = useStore();
    const { tenancy, setupRequired, setupRestricted } = useInstance();

    // On the registration page the auth buttons are redundant — the page itself is
    // the register action, and a "log in instead" link sits below the form.
    const isRegisterPage = location.pathname === '/register';
    // A single-tenant installation has no sign-up, only the one-time initial setup, unless that is reserved for the
    // configured owner account, who does it after logging in.
    const showRegister = tenancy !== 'single' || (setupRequired && !setupRestricted);
    const registerLabel = tenancy === 'single' ? t('home.setup') : t('header.register');

    const onClickLogin = () => {
        authService.login(`${window.location.origin}/dashboard`);
    };

    const onClickRegister = () => {
        navigate('/register');
    };

    return (
        <header className="mb-auto flex flex-wrap sm:justify-start sm:flex-nowrap z-50 w-full text-sm py-4">
            <nav className="w-full sm:flex sm:items-center sm:justify-between">
                <div className="flex items-center justify-between flex-shrink-0 ">
                    <Link to="/" className="flex-none text-xl font-semibold text-white focus:outline-none focus:opacity-80" aria-label="hopps">
                        <img src="/logo2.svg" alt="hopps" />
                    </Link>
                </div>
                <div className="basis-full grow flex justify-between flex-row">
                    <div className="flex flex-row">
                        <div className="w-10 shrink"></div>
                    </div>
                    {isAuthenticated ? (
                        <UserMenu />
                    ) : (
                        <div className="flex flex-row gap-5 items-center mt-0 ps-5">
                            {/* Logged-in accounts change it in their profile settings. */}
                            <LanguageSelector />
                            {!isRegisterPage && (
                                <>
                                    <Button variant="link" className="px-0" onClick={onClickLogin}>
                                        {t('header.login')}
                                    </Button>
                                    {showRegister && <Button onClick={onClickRegister}>{registerLabel}</Button>}
                                </>
                            )}
                        </div>
                    )}
                </div>
            </nav>
        </header>
    );
}

export default Header;
