import { useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate } from 'react-router-dom';

import { ConnectivityBanner } from '@/components/common/ConnectivityBanner/ConnectivityBanner';
import LanguageSelector from '@/components/common/LanguageSelector/LanguageSelector';
import LegalFooter from '@/components/common/LegalFooter/LegalFooter';
import Button from '@/components/ui/Button.tsx';
import { Tooltip, TooltipContent, TooltipProvider, TooltipTrigger } from '@/components/ui/shadecn/Tooltip';
import { useInstance } from '@/hooks/use-instance';
import authService from '@/services/auth/auth.service.ts';
import { useStore } from '@/store/store.ts';

function HomeView() {
    const { t } = useTranslation();
    const { isAuthenticated, isInitialized, identityProviderReachable, backendReachable } = useStore();
    const { tenancy, setupRequired, setupRestricted, organizationName } = useInstance();
    const navigate = useNavigate();

    // A single-tenant installation has no public sign-up: it offers the one-time setup until the organization exists,
    // and only the login afterwards. The login stays during the setup, so an account the identity provider already
    // knows can do the setup after logging in. A setup reserved for the owner account the operator configured is only
    // reachable by logging in with it. The hosted SaaS always offers both.
    const isSingle = tenancy === 'single';
    const showRegister = !isSingle || (setupRequired && !setupRestricted);
    const registerLabel = isSingle ? t('home.setup') : t('home.register');
    const subtitle = isSingle
        ? setupRequired
            ? setupRestricted
                ? t('home.setupOwnerSubtitle')
                : t('home.setupSubtitle')
            : organizationName
              ? t('home.singleTenantSubtitle', { organization: organizationName })
              : t('home.subtitle')
        : t('home.subtitle');

    useEffect(() => {
        if (isInitialized && isAuthenticated) {
            navigate('/dashboard');
        }
    }, [isAuthenticated, isInitialized, navigate]);

    const onClickRegister = () => {
        navigate('/register');
    };

    const onClickLogin = () => {
        authService.login(`${window.location.origin}/dashboard`);
    };

    const loginDisabled = identityProviderReachable === false;
    const registerDisabled = identityProviderReachable === false || backendReachable === false;

    return (
        <div className="relative flex flex-col min-h-screen">
            {/* Top right like on the registration page; out of the flow, so the centered content stays centered. */}
            <LanguageSelector className="absolute right-4 top-4 sm:right-10" />
            <div className="flex flex-1 flex-col items-center justify-center px-4">
                <ConnectivityBanner />
                <div className="flex flex-col md:flex-row items-center justify-center gap-8 md:gap-16 w-full max-w-4xl">
                    <img src="/logo.svg" alt="hopps" className="h-32 md:h-64 w-auto shrink-0" />
                    <div className="flex flex-col items-center md:items-start text-center md:text-left">
                        <img src="/logo3.svg" alt="hopps" className="h-12 md:h-16 w-auto mb-4" />
                        <p className="text-base md:text-lg text-black/70 dark:text-white/70 max-w-xl mb-8">{subtitle}</p>
                        <div className="flex flex-col sm:flex-row gap-4 w-full sm:w-auto">
                            <TooltipProvider>
                                {showRegister &&
                                    (registerDisabled ? (
                                        <Tooltip>
                                            <TooltipTrigger asChild>
                                                <span tabIndex={0} className="w-full sm:w-auto">
                                                    <Button disabled className="w-full sm:w-auto">
                                                        {registerLabel}
                                                    </Button>
                                                </span>
                                            </TooltipTrigger>
                                            <TooltipContent>{t('connectivity.buttonDisabledHint')}</TooltipContent>
                                        </Tooltip>
                                    ) : (
                                        <Button onClick={onClickRegister} className="w-full sm:w-auto">
                                            {registerLabel}
                                        </Button>
                                    ))}

                                {loginDisabled ? (
                                    <Tooltip>
                                        <TooltipTrigger asChild>
                                            <span tabIndex={0} className="w-full sm:w-auto">
                                                <Button variant="outline" disabled className="w-full sm:w-auto">
                                                    {t('home.login')}
                                                </Button>
                                            </span>
                                        </TooltipTrigger>
                                        <TooltipContent>{t('connectivity.buttonDisabledHint')}</TooltipContent>
                                    </Tooltip>
                                ) : (
                                    <Button variant="outline" onClick={onClickLogin} className="w-full sm:w-auto">
                                        {t('home.login')}
                                    </Button>
                                )}
                            </TooltipProvider>
                        </div>
                    </div>
                </div>
            </div>
            <LegalFooter />
        </div>
    );
}

export default HomeView;
