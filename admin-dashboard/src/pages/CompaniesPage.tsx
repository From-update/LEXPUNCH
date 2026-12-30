import React, { useEffect, useState } from 'react';
import { CheckSquare, Eye, EyeOff, KeyRound, Pencil, Plus, Power, Shield, Square, Users } from 'lucide-react';
import { api, extractErrorMessage } from '../lib/api';
import type { ApiEnvelope, Company, PageCatalogItem, PageResult } from '../types';
import { AlertBanner, EmptyState, LoadingState, Modal, PageHeader, StatusBadge } from '../components/UiPrimitives';

const DEFAULT_CORE_PAGES = [
  'overview',
  'branches',
  'departments',
  'employees',
  'attendance',
  'shifts',
  'leaves',
  'geofences',
  'notifications',
  'settings',
];

export function CompaniesPage() {
  const [items, setItems] = useState<Company[]>([]);
  const [catalog, setCatalog] = useState<PageCatalogItem[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [modalOpen, setModalOpen] = useState(false);

  const [accessCompany, setAccessCompany] = useState<Company | null>(null);
  const [selectedPages, setSelectedPages] = useState<string[]>([]);
  const [savingAccess, setSavingAccess] = useState(false);

  const [editCompany, setEditCompany] = useState<Company | null>(null);
  const [editForm, setEditForm] = useState({
    name: '',
    email: '',
    phone: '',
    industry: '',
    timezone: 'Asia/Kolkata',
    maxEmployees: '',
    newPassword: '',
    confirmPassword: '',
  });
  const [showEditPassword, setShowEditPassword] = useState(false);
  const [editError, setEditError] = useState('');
  const [savingEdit, setSavingEdit] = useState(false);

  const [form, setForm] = useState({
    name: '',
    slug: '',
    industry: '',
    email: '',
    phone: '',
    timezone: 'Asia/Kolkata',
    adminFullName: '',
    adminEmail: '',
    adminPassword: '',
  });

  const load = async () => {
    setLoading(true);
    try {
      const [compRes, catRes] = await Promise.all([
        api.get<ApiEnvelope<PageResult<Company>>>('/companies?page=0&size=50'),
        api.get<ApiEnvelope<PageCatalogItem[]>>('/companies/pages-catalog').catch(() => null),
      ]);
      setItems(compRes.data.data.items);
      if (catRes?.data?.data) {
        setCatalog(catRes.data.data);
      }
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void load();
  }, []);

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    try {
      await api.post('/companies', form);
      setSuccess(`Company "${form.name}" onboarded with initial admin account.`);
      setModalOpen(false);
      setForm({
        name: '', slug: '', industry: '', email: '', phone: '',
        timezone: 'Asia/Kolkata', adminFullName: '', adminEmail: '', adminPassword: '',
      });
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  const toggleStatus = async (c: Company) => {
    const next = c.status === 'SUSPENDED' ? 'ACTIVE' : 'SUSPENDED';
    try {
      await api.patch(`/companies/${c.id}/status`, { status: next });
      setSuccess(`${c.name} marked ${next}.`);
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  const openPageAccess = (c: Company) => {
    setAccessCompany(c);
    const current = c.enabledPages && c.enabledPages.length > 0
      ? c.enabledPages
      : catalog.map((item) => item.key);
    setSelectedPages(current);
  };

  const togglePageKey = (key: string) => {
    setSelectedPages((prev) =>
      prev.includes(key) ? prev.filter((k) => k !== key) : [...prev, key]
    );
  };

  const handleSavePageAccess = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!accessCompany) return;
    if (selectedPages.length === 0) {
      setError('Select at least one enabled page for the company.');
      return;
    }
    setSavingAccess(true);
    setError('');
    try {
      await api.put(`/companies/${accessCompany.id}/page-access`, {
        enabledPages: selectedPages,
      });
      setSuccess(`Updated page access for ${accessCompany.name} (${selectedPages.length} modules enabled).`);
      setAccessCompany(null);
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setSavingAccess(false);
    }
  };

  const openEditCompany = (c: Company) => {
    setEditError('');
    setShowEditPassword(false);
    setEditCompany(c);
    setEditForm({
      name: c.name,
      email: c.email,
      phone: c.phone || '',
      industry: c.industry || '',
      timezone: c.timezone || 'Asia/Kolkata',
      maxEmployees: c.maxEmployeesOverride != null ? String(c.maxEmployeesOverride) : '',
      newPassword: '',
      confirmPassword: '',
    });
  };

  const handleSaveEdit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editCompany) return;
    setEditError('');
    setError('');

    const rawLimit = editForm.maxEmployees.trim();
    let parsedLimit: number | null = null;
    if (rawLimit !== '') {
      parsedLimit = Number(rawLimit);
      if (!Number.isInteger(parsedLimit) || parsedLimit < 1 || parsedLimit > 100000) {
        setEditError('Employee count limit must be a whole number between 1 and 100,000.');
        return;
      }
    }

    const hasPwdChange = Boolean(editForm.newPassword || editForm.confirmPassword);
    if (hasPwdChange) {
      if (editForm.newPassword.length < 8) {
        setEditError('New admin password must be at least 8 characters.');
        return;
      }
      if (editForm.newPassword !== editForm.confirmPassword) {
        setEditError('New password and confirmation do not match.');
        return;
      }
    }

    setSavingEdit(true);
    try {
      await api.put(`/companies/${editCompany.id}`, {
        name: editForm.name,
        legalName: editCompany.legalName ?? null,
        industry: editForm.industry || null,
        email: editForm.email,
        phone: editForm.phone || null,
        website: editCompany.website ?? null,
        address: editCompany.address ?? null,
        timezone: editForm.timezone,
        geofenceEnabled: editCompany.geofenceEnabled,
        allowGeofenceException: editCompany.allowGeofenceException,
        requireFaceLiveness: editCompany.requireFaceLiveness,
        faceMatchThreshold: editCompany.faceMatchThreshold,
        faceDetectionThreshold: editCompany.faceDetectionThreshold,
        biometricRetentionDays: editCompany.biometricRetentionDays,
      });

      const currentOverride = editCompany.maxEmployeesOverride ?? null;
      const limitChanged = parsedLimit !== currentOverride;
      if (limitChanged) {
        await api.patch(`/companies/${editCompany.id}/employee-limit`, {
          maxEmployees: parsedLimit,
        });
      }

      if (hasPwdChange) {
        await api.patch(`/companies/${editCompany.id}/admin-password`, {
          newPassword: editForm.newPassword,
          adminEmail: editCompany.adminEmail || undefined,
        });
      }

      const updates: string[] = ['company details'];
      if (limitChanged) updates.push('employee limit');
      if (hasPwdChange) updates.push('admin password');
      setSuccess(`Updated "${editForm.name}" (${updates.join(', ')}).`);
      setEditCompany(null);
      await load();
    } catch (err) {
      setEditError(extractErrorMessage(err));
    } finally {
      setSavingEdit(false);
    }
  };

  return (
    <div>
      <PageHeader
        title="Tenant Companies"
        subtitle="Onboard businesses, manage active subscriptions, and control account access."
        actions={
          <button onClick={() => setModalOpen(true)} className="lex-btn-primary">
            <Plus className="h-4 w-4" />
            <span>Onboard Company</span>
          </button>
        }
      />
      <AlertBanner type="error" message={error} onClose={() => setError('')} />
      <AlertBanner type="success" message={success} onClose={() => setSuccess('')} />

      {loading ? (
        <LoadingState />
      ) : items.length === 0 ? (
        <EmptyState title="No companies onboarded" description="Click Onboard Company to provision your first tenant organization." />
      ) : (
        <div className="lex-card overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-[#F8F7FA] text-xs uppercase text-slate-500 dark:bg-white/5 dark:text-slate-400">
              <tr>
                <th className="px-6 py-3">Company</th>
                <th className="px-6 py-3">Email</th>
                <th className="px-6 py-3">Timezone</th>
                <th className="px-6 py-3">Employees</th>
                <th className="px-6 py-3">Page Access</th>
                <th className="px-6 py-3">Status</th>
                <th className="px-6 py-3 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 dark:divide-white/10">
              {items.map((c) => {
                const enabledCount = c.enabledPages?.length ?? catalog.length ?? 14;
                const totalCount = catalog.length || 14;
                return (
                <tr key={c.id}>
                  <td className="px-6 py-4">
                    <div className="font-semibold">{c.name}</div>
                    <div className="text-xs text-slate-400">/{c.slug}</div>
                  </td>
                  <td className="px-6 py-4">{c.email}</td>
                  <td className="px-6 py-4">{c.timezone}</td>
                  <td className="px-6 py-4">
                    <span className="font-semibold">{c.activeEmployees}</span>
                    <span className="text-xs text-slate-400">
                      {' '}/ {c.maxEmployeesLimit ?? 'Unlimited'}
                    </span>
                    {c.maxEmployeesOverride != null && (
                      <span className="ml-1.5 rounded bg-purple-100 px-1.5 py-0.5 text-[10px] font-semibold text-[#651A8A] dark:bg-purple-950/60 dark:text-purple-200">
                        Custom
                      </span>
                    )}
                  </td>
                  <td className="px-6 py-4">
                    <span className="inline-flex items-center gap-1.5 rounded-full bg-purple-100 px-2.5 py-0.5 text-xs font-semibold text-[#651A8A] dark:bg-purple-950/60 dark:text-purple-200">
                      <Shield className="h-3 w-3" />
                      {enabledCount} / {totalCount} pages
                    </span>
                  </td>
                  <td className="px-6 py-4"><StatusBadge status={c.status} /></td>
                  <td className="px-6 py-4 text-right">
                    <div className="inline-flex flex-wrap justify-end gap-2">
                      <button
                        type="button"
                        onClick={() => openEditCompany(c)}
                        className="lex-btn-secondary py-1.5 text-xs"
                        title="Edit company details or reset admin password"
                      >
                        <Pencil className="h-3.5 w-3.5" />
                        <span>Edit</span>
                      </button>
                      <button
                        type="button"
                        onClick={() => openPageAccess(c)}
                        className="lex-btn-secondary py-1.5 text-xs text-[#AB2CB3]"
                      >
                        <Shield className="h-3.5 w-3.5" />
                        <span>Page Access</span>
                      </button>
                      <button onClick={() => void toggleStatus(c)} className="lex-btn-secondary py-1.5 text-xs">
                        <Power className="h-3.5 w-3.5" />
                        <span>{c.status === 'SUSPENDED' ? 'Activate' : 'Suspend'}</span>
                      </button>
                    </div>
                  </td>
                </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}

      <Modal open={modalOpen} title="Onboard New Company" onClose={() => setModalOpen(false)}>
        <form onSubmit={(e) => void handleCreate(e)} className="grid gap-4 sm:grid-cols-2">
          <div>
            <label className="mb-1 block text-xs font-semibold">Company Name</label>
            <input className="lex-input" required value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold">Slug (lowercase)</label>
            <input className="lex-input" required pattern="^[a-z0-9-]+$" value={form.slug} onChange={(e) => setForm({ ...form, slug: e.target.value })} placeholder="acme-corp" />
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold">Company Email</label>
            <input type="email" className="lex-input" required value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} />
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold">Timezone</label>
            <input className="lex-input" required value={form.timezone} onChange={(e) => setForm({ ...form, timezone: e.target.value })} />
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold">Admin Full Name</label>
            <input className="lex-input" required value={form.adminFullName} onChange={(e) => setForm({ ...form, adminFullName: e.target.value })} />
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold">Admin Login Email</label>
            <input type="email" className="lex-input" required value={form.adminEmail} onChange={(e) => setForm({ ...form, adminEmail: e.target.value })} />
          </div>
          <div className="sm:col-span-2">
            <label className="mb-1 block text-xs font-semibold">Initial Admin Password (min 8 chars)</label>
            <input type="password" minLength={8} className="lex-input" required value={form.adminPassword} onChange={(e) => setForm({ ...form, adminPassword: e.target.value })} />
          </div>
          <div className="flex justify-end gap-2 sm:col-span-2">
            <button type="button" onClick={() => setModalOpen(false)} className="lex-btn-secondary">Cancel</button>
            <button type="submit" className="lex-btn-primary">Create Company</button>
          </div>
        </form>
      </Modal>

      <Modal
        open={Boolean(accessCompany)}
        title={`Page Access Control — ${accessCompany?.name ?? ''}`}
        onClose={() => setAccessCompany(null)}
        maxWidth="max-w-2xl"
      >
        <form onSubmit={(e) => void handleSavePageAccess(e)}>
          <p className="mb-4 text-xs text-slate-500 dark:text-slate-400">
            Enable or restrict admin portal pages and corresponding backend APIs for this company. Changes apply immediately on the tenant's next request.
          </p>

          <div className="mb-4 flex flex-wrap gap-2">
            <button
              type="button"
              onClick={() => setSelectedPages(catalog.map((c) => c.key))}
              className="lex-btn-secondary py-1.5 text-xs"
            >
              Enable All ({catalog.length})
            </button>
            <button
              type="button"
              onClick={() => setSelectedPages(DEFAULT_CORE_PAGES)}
              className="lex-btn-secondary py-1.5 text-xs"
            >
              Core Attendance Only
            </button>
          </div>

          <div className="grid gap-2.5 sm:grid-cols-2">
            {catalog.map((page) => {
              const checked = selectedPages.includes(page.key);
              return (
                <button
                  key={page.key}
                  type="button"
                  onClick={() => togglePageKey(page.key)}
                  className={`flex items-start gap-3 rounded-xl border p-3 text-left transition ${
                    checked
                      ? 'border-[#AB2CB3] bg-purple-50/70 dark:border-[#D946EF]/60 dark:bg-purple-950/30'
                      : 'border-slate-200 bg-white opacity-70 hover:opacity-100 dark:border-white/10 dark:bg-[#17151D]'
                  }`}
                >
                  {checked ? (
                    <CheckSquare className="mt-0.5 h-4 w-4 shrink-0 text-[#AB2CB3]" />
                  ) : (
                    <Square className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />
                  )}
                  <div>
                    <div className="text-sm font-semibold">{page.label}</div>
                    <div className="text-[11px] text-slate-500 dark:text-slate-400">{page.description}</div>
                  </div>
                </button>
              );
            })}
          </div>

          <div className="mt-5 flex items-center justify-between border-t border-slate-100 pt-4 dark:border-white/10">
            <span className="text-xs font-medium text-slate-500">
              {selectedPages.length} of {catalog.length} pages enabled
            </span>
            <div className="flex gap-2">
              <button type="button" onClick={() => setAccessCompany(null)} className="lex-btn-secondary">Cancel</button>
              <button type="submit" disabled={savingAccess} className="lex-btn-primary">
                {savingAccess ? 'Saving...' : 'Save Page Access'}
              </button>
            </div>
          </div>
        </form>
      </Modal>

      <Modal
        open={Boolean(editCompany)}
        title={`Edit Company — ${editCompany?.name ?? ''}`}
        onClose={() => setEditCompany(null)}
        maxWidth="max-w-xl"
      >
        <form onSubmit={(e) => void handleSaveEdit(e)} className="space-y-4">
          <AlertBanner type="error" message={editError} onClose={() => setEditError('')} />

          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-xs font-semibold">Company Name</label>
              <input
                className="lex-input"
                required
                value={editForm.name}
                onChange={(e) => setEditForm({ ...editForm, name: e.target.value })}
              />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold">Company Email</label>
              <input
                type="email"
                className="lex-input"
                required
                value={editForm.email}
                onChange={(e) => setEditForm({ ...editForm, email: e.target.value })}
              />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold">Phone</label>
              <input
                className="lex-input"
                value={editForm.phone}
                onChange={(e) => setEditForm({ ...editForm, phone: e.target.value })}
              />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold">Timezone</label>
              <input
                className="lex-input"
                required
                value={editForm.timezone}
                onChange={(e) => setEditForm({ ...editForm, timezone: e.target.value })}
              />
            </div>
            <div className="sm:col-span-2">
              <label className="mb-1 block text-xs font-semibold">Industry</label>
              <input
                className="lex-input"
                value={editForm.industry}
                onChange={(e) => setEditForm({ ...editForm, industry: e.target.value })}
              />
            </div>
          </div>

          <div className="rounded-xl border border-slate-200 bg-[#F8F7FA] p-4 dark:border-white/10 dark:bg-white/5">
            <div className="mb-2 flex items-center justify-between gap-2">
              <div className="flex items-center gap-2 text-xs font-bold uppercase tracking-wide text-[#651A8A] dark:text-fuchsia-300">
                <Users className="h-3.5 w-3.5" />
                <span>Employee Count &amp; Seat Limit</span>
              </div>
              <span className="rounded-full bg-purple-100 px-2.5 py-0.5 text-[11px] font-semibold text-[#651A8A] dark:bg-purple-950/60 dark:text-purple-200">
                {editCompany?.activeEmployees ?? 0} active · {editCompany?.subscriptionPlanName || 'Starter'}
              </span>
            </div>
            <div className="grid items-end gap-3 sm:grid-cols-2">
              <div>
                <label className="mb-1 block text-xs font-semibold">Max Employee Count (Seat Limit)</label>
                <input
                  type="number"
                  min={1}
                  max={100000}
                  step={1}
                  className="lex-input"
                  placeholder={`Plan default (${editCompany?.maxEmployeesLimit ?? 'Unlimited'})`}
                  value={editForm.maxEmployees}
                  onChange={(e) => setEditForm({ ...editForm, maxEmployees: e.target.value })}
                />
              </div>
              <div className="flex items-center justify-between gap-2 pb-1 text-[11px] text-slate-500 dark:text-slate-400">
                <span>Leave blank to use subscription plan limit, or set custom count.</span>
                {editForm.maxEmployees.trim() !== '' && (
                  <button
                    type="button"
                    onClick={() => setEditForm({ ...editForm, maxEmployees: '' })}
                    className="shrink-0 font-semibold text-[#AB2CB3] hover:underline"
                  >
                    Use Default
                  </button>
                )}
              </div>
            </div>
          </div>

          <div className="rounded-xl border border-slate-200 bg-[#F8F7FA] p-4 dark:border-white/10 dark:bg-white/5">
            <div className="mb-2 flex items-center justify-between">
              <div className="flex items-center gap-2 text-xs font-bold uppercase tracking-wide text-[#651A8A] dark:text-fuchsia-300">
                <KeyRound className="h-3.5 w-3.5" />
                <span>Reset Company Admin Password</span>
              </div>
              {editCompany?.adminEmail && (
                <span className="rounded-full bg-purple-100 px-2.5 py-0.5 text-[11px] font-semibold text-[#651A8A] dark:bg-purple-950/60 dark:text-purple-200">
                  {editCompany.adminEmail}
                </span>
              )}
            </div>
            <p className="mb-3 text-[11px] text-slate-500 dark:text-slate-400">
              Leave blank to keep the existing password. Changing it immediately revokes active admin sessions and unlocks any failed-login lockout.
            </p>
            <div className="grid gap-3 sm:grid-cols-2">
              <div>
                <label className="mb-1 block text-xs font-semibold">New Password (min 8 chars)</label>
                <div className="relative">
                  <input
                    type={showEditPassword ? 'text' : 'password'}
                    minLength={8}
                    maxLength={128}
                    className="lex-input pr-9"
                    placeholder="Leave blank to keep current"
                    value={editForm.newPassword}
                    onChange={(e) => setEditForm({ ...editForm, newPassword: e.target.value })}
                  />
                  <button
                    type="button"
                    onClick={() => setShowEditPassword((prev) => !prev)}
                    className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
                    title={showEditPassword ? 'Hide password' : 'Show password'}
                  >
                    {showEditPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                  </button>
                </div>
              </div>
              <div>
                <label className="mb-1 block text-xs font-semibold">Confirm New Password</label>
                <input
                  type={showEditPassword ? 'text' : 'password'}
                  minLength={8}
                  maxLength={128}
                  className="lex-input"
                  placeholder="Repeat new password"
                  value={editForm.confirmPassword}
                  onChange={(e) => setEditForm({ ...editForm, confirmPassword: e.target.value })}
                />
              </div>
            </div>
          </div>

          <div className="flex justify-end gap-2 border-t border-slate-100 pt-4 dark:border-white/10">
            <button type="button" onClick={() => setEditCompany(null)} className="lex-btn-secondary">Cancel</button>
            <button type="submit" disabled={savingEdit} className="lex-btn-primary">
              {savingEdit ? 'Saving...' : 'Save Changes'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
