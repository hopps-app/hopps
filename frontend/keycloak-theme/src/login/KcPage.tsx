import { Suspense, lazy } from "react";
import type { ClassKey } from "keycloakify/login";
import type { TemplateProps } from "keycloakify/login/TemplateProps";
import DefaultPage from "keycloakify/login/DefaultPage";

import type { KcContext } from "./KcContext";
import { useI18n, type I18n } from "./i18n";

import DefaultTemplate from "keycloakify/login/Template";

import hoppsLogo from "../assets/hopps-logo.svg";

import "./main.css";

const UserProfileFormFields = lazy(
    () => import("keycloakify/login/UserProfileFormFields")
);

const Login = lazy(() => import("./Login"));
const LoginConfigTotp = lazy(() => import("./LoginConfigTotp"));

const doMakeUserConfirmPassword = true;

// Shared template with the hopps logo + subtitle header. Reused by every page
// (DefaultPage and the ejected pages below) so the branded header stays
// consistent across the whole login theme.
const HoppsTemplate = ({
    kcContext,
    i18n,
    children,
    ...props
}: TemplateProps<KcContext, I18n>) => {
    const { msg } = i18n;
    // The "Welcome back! Please enter your credentials" greeting only fits the
    // login page. Every other page (update password, 2FA setup, ...) shows its
    // own title here instead, since the theme hides the default page title.
    const subtitle =
        kcContext.pageId === "login.ftl" ? msg("loginSubtitle") : props.headerNode;
    return (
        <DefaultTemplate {...props} kcContext={kcContext} i18n={i18n}>
            <div id="kc-header-wrapper" className="custom-header">
                <img src={hoppsLogo} alt="hopps Logo" className="custom-logo" />
                {subtitle && <p className="custom-subtitle">{subtitle}</p>}
            </div>
            {children}
        </DefaultTemplate>
    );
};

export default function KcPage(props: { kcContext: KcContext }) {
    const { kcContext } = props;

    const { i18n } = useI18n({ kcContext });

    return (
        <Suspense>
            {(() => {
                switch (kcContext.pageId) {
                    case "login.ftl":
                        return (
                            <Login
                                kcContext={kcContext}
                                i18n={i18n}
                                classes={classes}
                                Template={HoppsTemplate}
                                doUseDefaultCss={true}
                            />
                        );
                    case "login-config-totp.ftl":
                        return (
                            <LoginConfigTotp
                                kcContext={kcContext}
                                i18n={i18n}
                                classes={classes}
                                Template={HoppsTemplate}
                                doUseDefaultCss={true}
                            />
                        );
                    default:
                        return (
                            <DefaultPage
                                kcContext={kcContext}
                                i18n={i18n}
                                classes={classes}
                                Template={HoppsTemplate}
                                doUseDefaultCss={true}
                                UserProfileFormFields={UserProfileFormFields}
                                doMakeUserConfirmPassword={doMakeUserConfirmPassword}
                            />
                        );
                }
            })()}
        </Suspense>
    );
}

const classes = {} satisfies { [key in ClassKey]?: string };
