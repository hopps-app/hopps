import { ArrowLeft, ExternalLink, Link2, Plus, Unlink, UserMinus, UserPlus } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useNavigate, useParams } from 'react-router-dom';

import Button from '@/components/ui/Button';
import { useOpenVerband } from '@/features/organizations/useOpenOrganization';
import { fetchVerbaende, fetchVerband, removeManager, verbandError } from '@/features/verbaende/api';
import AppointManagerDialog from '@/features/verbaende/AppointManagerDialog';
import AttachOrganizationDialog from '@/features/verbaende/AttachOrganizationDialog';
import CreateVerbandDialog from '@/features/verbaende/CreateVerbandDialog';
import DetachOrganizationDialog from '@/features/verbaende/DetachOrganizationDialog';
import { SUB_ASSOCIATIONS_ENABLED } from '@/features/verbaende/features';
import type { ManagerStatus, VerbandDetail, VerbandManager, VerbandOrganization, VerbandRow } from '@/features/verbaende/types';
import { cn } from '@/lib/utils';

type Modal =
    | { kind: 'none' }
    | { kind: 'appoint' }
    | { kind: 'attach' }
    | { kind: 'detach'; organization: VerbandOrganization }
    | { kind: 'sub'; verbaende: VerbandRow[] };

const STATUS_TONE: Record<ManagerStatus, string> = {
    ACTIVE: 'badge--pos',
    INVITED: 'badge--neutral',
    INVITATION_FAILED: 'badge--warn',
};

/**
 * One association: where it sits in the tree, its managers (the hopps team appoints the first one) and its
 * organizations (attached from the existing ones, detached with a member who becomes the owner).
 */
export default function VerbandDetailView() {
    const { t } = useTranslation();
    const navigate = useNavigate();
    const { slug = '' } = useParams<{ slug: string }>();

    // Remembers which association was loaded, so another slug (a sub-association opened from here) shows as loading.
    // A failed load keeps whether the association does not exist (404) or the request failed otherwise.
    const [loaded, setLoaded] = useState<{ slug: string; verband: VerbandDetail | null; failure?: 'notfound' | 'failed' } | null>(null);
    const [modal, setModal] = useState<Modal>({ kind: 'none' });
    const [confirmRemove, setConfirmRemove] = useState<number | null>(null);
    const [removeError, setRemoveError] = useState<string | null>(null);
    const [busy, setBusy] = useState(false);
    const [subError, setSubError] = useState<string | null>(null);
    const { open: openVerband, openingId: openingSlug, error: openError } = useOpenVerband();

    const load = useCallback(() => {
        fetchVerband(slug)
            .then((v) => setLoaded({ slug, verband: v }))
            .catch((e) => {
                console.error('Failed to load association:', e);
                setLoaded({ slug, verband: null, failure: verbandError(e) === 'notFound' ? 'notfound' : 'failed' });
            });
    }, [slug]);

    useEffect(load, [load]);

    const verband = loaded?.slug === slug ? loaded.verband : null;
    const state = loaded?.slug !== slug ? 'loading' : verband ? 'ready' : (loaded.failure ?? 'failed');

    const closeAndReload = () => {
        setModal({ kind: 'none' });
        load();
    };

    const handleRemove = async (manager: VerbandManager) => {
        setBusy(true);
        setRemoveError(null);
        try {
            await removeManager(slug, manager.id);
            setConfirmRemove(null);
            load();
        } catch (e) {
            console.error('Failed to remove manager:', e);
            setRemoveError(t('verbaende.errors.failed'));
        } finally {
            setBusy(false);
        }
    };

    const openSubAssociation = () => {
        setSubError(null);
        fetchVerbaende()
            .then((verbaende) => setModal({ kind: 'sub', verbaende }))
            .catch((e) => {
                console.error('Failed to load associations:', e);
                setSubError(t('verbaende.errors.loadVerbaende'));
            });
    };

    if (state === 'loading') {
        return (
            <div className="flex flex-col items-center justify-center gap-3 text-ink-2 min-h-[60vh]">
                <span className="spinner" />
                <span className="text-[14px]">{t('common.loading')}</span>
            </div>
        );
    }

    if (state !== 'ready' || !verband) {
        return (
            <div className="fade-up">
                <BackLink label={t('verbaende.detail.back')} onClick={() => navigate('/verbaende')} />
                <div className="card card--flat p-10 text-center mt-4">
                    {state === 'notfound' ? (
                        <p className="text-[14px] text-ink-2">{t('verbaende.detail.notFound')}</p>
                    ) : (
                        <p className="text-[14px] text-neg-ink">{t('verbaende.detail.loadError')}</p>
                    )}
                </div>
            </div>
        );
    }

    return (
        <div className="fade-up pb-10">
            <BackLink label={t('verbaende.detail.back')} onClick={() => navigate('/verbaende')} />

            <div className="flex items-start justify-between gap-4 mt-4 flex-wrap">
                <div className="min-w-0">
                    <h1 className="text-[27px] font-extrabold text-ink">{verband.name}</h1>
                    <p className="text-[14px] text-ink-2 mt-1">
                        {verband.slug}
                        {SUB_ASSOCIATIONS_ENABLED && verband.parent && (
                            <>
                                {' · '}
                                {t('verbaende.detail.below')}{' '}
                                <button
                                    type="button"
                                    className="hover:underline"
                                    style={{ color: 'var(--pp-ink)' }}
                                    onClick={() => navigate(`/verbaende/${verband.parent!.slug}`)}
                                >
                                    {verband.parent.name}
                                </button>
                            </>
                        )}
                    </p>
                </div>
                <div className="flex flex-col items-end gap-1.5">
                    <div className="flex items-center gap-2.5 flex-wrap justify-end">
                        {/* Support access: the member app, in this association, under the administrator's own login. */}
                        <Button
                            className="px-4"
                            disabled={openingSlug !== null}
                            title={t('verbaende.open.hint')}
                            onClick={() => void openVerband(verband.slug)}
                        >
                            <ExternalLink size={16} />
                            {openingSlug === null ? t('verbaende.open.action') : t('verbaende.open.opening')}
                        </Button>
                        {SUB_ASSOCIATIONS_ENABLED && (
                            <Button variant="outline" className="px-4" onClick={openSubAssociation}>
                                <Plus size={16} />
                                {t('verbaende.detail.createSub')}
                            </Button>
                        )}
                    </div>
                    {SUB_ASSOCIATIONS_ENABLED && subError && <p className="text-[13px] text-neg-ink">{subError}</p>}
                </div>
            </div>
            {openError && (
                <p role="alert" className="mt-3 text-[13.5px] text-neg-ink">
                    {openError}
                </p>
            )}

            <div className="grid grid-cols-1 lg:grid-cols-2 gap-5 mt-6 items-start">
                <Section
                    title={t('verbaende.managers.title')}
                    hint={
                        !SUB_ASSOCIATIONS_ENABLED
                            ? t('verbaende.managers.hintFlat')
                            : verband.parent
                              ? t('verbaende.managers.hintSub')
                              : t('verbaende.managers.hint')
                    }
                    action={
                        <Button variant="outline" size="sm" className="px-3" onClick={() => setModal({ kind: 'appoint' })}>
                            <UserPlus size={15} />
                            {verband.managers.length === 0 ? t('verbaende.managers.appointFirst') : t('verbaende.managers.appoint')}
                        </Button>
                    }
                >
                    {verband.managers.length === 0 ? (
                        <p className="py-3.5 text-[13.5px] text-ink-2">{t('verbaende.managers.empty')}</p>
                    ) : (
                        <div className="flex flex-col gap-2 mt-3">
                            {verband.managers.map((m) => {
                                const name = `${m.firstName} ${m.lastName}`.trim() || m.email;
                                return (
                                    <Row key={m.id} title={name} subtitle={m.email}>
                                        <span className={cn('badge', STATUS_TONE[m.status])}>{t(`verbaende.managers.status.${m.status}`)}</span>
                                        {confirmRemove === m.id ? (
                                            <Button variant="destructive" size="sm" className="px-3" disabled={busy} onClick={() => handleRemove(m)}>
                                                {t('verbaende.managers.removeConfirm')}
                                            </Button>
                                        ) : (
                                            <button
                                                type="button"
                                                className="w-8 h-8 grid place-items-center rounded-lg text-ink-2 hover:text-ink hover:bg-black/5 transition-colors"
                                                aria-label={t('verbaende.managers.remove', { name })}
                                                title={t('verbaende.managers.remove', { name })}
                                                onClick={() => {
                                                    setRemoveError(null);
                                                    setConfirmRemove(m.id);
                                                }}
                                            >
                                                <UserMinus size={17} />
                                            </button>
                                        )}
                                    </Row>
                                );
                            })}
                        </div>
                    )}
                    {removeError && <p className="text-[13px] text-neg-ink mt-2">{removeError}</p>}
                </Section>

                <div className="flex flex-col gap-5">
                    <Section
                        title={t('verbaende.organizations.title')}
                        action={
                            <Button variant="outline" size="sm" className="px-3" onClick={() => setModal({ kind: 'attach' })}>
                                <Link2 size={15} />
                                {t('verbaende.organizations.attach')}
                            </Button>
                        }
                    >
                        {verband.organizations.length === 0 ? (
                            <p className="py-3.5 text-[13.5px] text-ink-2">{t('verbaende.organizations.empty')}</p>
                        ) : (
                            <div className="flex flex-col gap-2 mt-3">
                                {verband.organizations.map((o) => (
                                    <Row key={o.id} title={o.name} subtitle={o.slug} onClick={() => navigate(`/organizations/${o.id}`)}>
                                        <button
                                            type="button"
                                            className="w-8 h-8 grid place-items-center rounded-lg text-ink-2 hover:text-ink hover:bg-black/5 transition-colors"
                                            aria-label={t('verbaende.organizations.detachFor', { name: o.name })}
                                            title={t('verbaende.organizations.detachFor', { name: o.name })}
                                            onClick={(e) => {
                                                e.stopPropagation();
                                                setModal({ kind: 'detach', organization: o });
                                            }}
                                        >
                                            <Unlink size={17} />
                                        </button>
                                    </Row>
                                ))}
                            </div>
                        )}
                    </Section>

                    {SUB_ASSOCIATIONS_ENABLED && (
                        <Section title={t('verbaende.detail.unterverbaende')}>
                            {verband.unterverbaende.length === 0 ? (
                                <p className="py-3.5 text-[13.5px] text-ink-2">{t('verbaende.detail.noUnterverbaende')}</p>
                            ) : (
                                <div className="flex flex-col gap-2 mt-3">
                                    {verband.unterverbaende.map((u) => (
                                        <Row key={u.slug} title={u.name} subtitle={u.slug} onClick={() => navigate(`/verbaende/${u.slug}`)} />
                                    ))}
                                </div>
                            )}
                        </Section>
                    )}
                </div>
            </div>

            {modal.kind === 'appoint' && <AppointManagerDialog verband={verband} onClose={() => setModal({ kind: 'none' })} onAppointed={closeAndReload} />}
            {modal.kind === 'attach' && <AttachOrganizationDialog verband={verband} onClose={() => setModal({ kind: 'none' })} onAttached={closeAndReload} />}
            {modal.kind === 'detach' && (
                <DetachOrganizationDialog
                    verband={verband}
                    organization={modal.organization}
                    onClose={() => setModal({ kind: 'none' })}
                    onDetached={closeAndReload}
                />
            )}
            {modal.kind === 'sub' && (
                <CreateVerbandDialog
                    verbaende={modal.verbaende}
                    parentSlug={verband.slug}
                    onClose={() => setModal({ kind: 'none' })}
                    onCreated={(created) => {
                        setModal({ kind: 'none' });
                        navigate(`/verbaende/${created}`);
                    }}
                />
            )}
        </div>
    );
}

/** One card with an eyebrow heading, an optional hint and a right-hand action. */
function Section({ title, hint, action, children }: { title: string; hint?: string; action?: React.ReactNode; children: React.ReactNode }) {
    return (
        <div className="card px-[18px] pt-4 pb-4">
            <div className="flex items-center justify-between gap-3 mb-1">
                <div className="eyebrow">{title}</div>
                {action}
            </div>
            {hint && <p className="text-[12.5px] text-ink-2">{hint}</p>}
            {children}
        </div>
    );
}

/** A list entry: title and subtitle, with controls on the right; clickable when it leads somewhere. */
function Row({ title, subtitle, onClick, children }: { title: string; subtitle: string; onClick?: () => void; children?: React.ReactNode }) {
    return (
        <div
            className={cn('flex items-center gap-3 rounded-xl px-3 py-2.5', onClick && 'cursor-pointer hover:bg-black/5')}
            style={{ background: 'var(--surface-2)' }}
            onClick={onClick}
        >
            <div className="min-w-0 flex-1">
                <div className="text-[14px] font-bold text-ink truncate">{title}</div>
                <div className="text-[12.5px] text-ink-2 truncate">{subtitle}</div>
            </div>
            {children}
        </div>
    );
}

function BackLink({ label, onClick }: { label: string; onClick: () => void }) {
    return (
        <button type="button" onClick={onClick} className="flex items-center gap-1.5 text-[13.5px] font-semibold text-ink-2 hover:text-ink transition-colors">
            <ArrowLeft size={16} />
            {label}
        </button>
    );
}
