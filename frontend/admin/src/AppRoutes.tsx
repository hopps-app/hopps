import { lazy, Suspense } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';

import HomeView from '@/components/views/HomeView';
import AdminGuard from '@/guards/AdminGuard';
import AdminLayout from '@/layouts/AdminLayout';
import { hopplerEnabled } from '@/services/apiClient';

const OverviewView = lazy(() => import('@/components/views/OverviewView'));
const OrganizationsView = lazy(() => import('@/components/views/OrganizationsView'));
const OrganizationDetailView = lazy(() => import('@/components/views/OrganizationDetailView'));
const TemplatesView = lazy(() => import('@/components/views/TemplatesView'));
const VerbaendeView = lazy(() => import('@/components/views/VerbaendeView'));
const VerbandDetailView = lazy(() => import('@/components/views/VerbandDetailView'));
const ReportsView = lazy(() => import('@/components/views/ReportsView'));
const FaqView = lazy(() => import('@/components/views/FaqView'));

function LazyRoute({ children }: { children: React.ReactNode }) {
    return <Suspense fallback={null}>{children}</Suspense>;
}

export default function AppRoutes() {
    return (
        <Routes>
            <Route
                element={
                    <AdminGuard>
                        <AdminLayout />
                    </AdminGuard>
                }
            >
                <Route path="/" element={<Navigate to="/organizations" replace />} />
                <Route
                    path="/overview"
                    element={
                        <LazyRoute>
                            <OverviewView />
                        </LazyRoute>
                    }
                />
                <Route
                    path="/organizations"
                    element={
                        <LazyRoute>
                            <OrganizationsView />
                        </LazyRoute>
                    }
                />
                <Route
                    path="/organizations/:id"
                    element={
                        <LazyRoute>
                            <OrganizationDetailView />
                        </LazyRoute>
                    }
                />
                <Route
                    path="/verbaende"
                    element={
                        <LazyRoute>
                            <VerbaendeView />
                        </LazyRoute>
                    }
                />
                <Route
                    path="/verbaende/:slug"
                    element={
                        <LazyRoute>
                            <VerbandDetailView />
                        </LazyRoute>
                    }
                />
                <Route
                    path="/templates"
                    element={
                        <LazyRoute>
                            <TemplatesView />
                        </LazyRoute>
                    }
                />
                {hopplerEnabled && (
                    <Route
                        path="/reports"
                        element={
                            <LazyRoute>
                                <ReportsView />
                            </LazyRoute>
                        }
                    />
                )}
                {hopplerEnabled && (
                    <Route
                        path="/faq"
                        element={
                            <LazyRoute>
                                <FaqView />
                            </LazyRoute>
                        }
                    />
                )}
                {/* Unmatched paths fall through to HomeView rather than the org list,
                    so a typo'd URL is visible instead of silently landing somewhere real. */}
                <Route path="*" element={<HomeView />} />
            </Route>
        </Routes>
    );
}
