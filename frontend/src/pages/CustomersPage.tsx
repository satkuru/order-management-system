import { useState, type FormEvent } from 'react';
import { ApiError, api } from '../api/client';
import { useAsync } from '../hooks';
import { formatDateTime } from '../utils/format';
import { PageHeader } from '../components/PageHeader';
import { Loading } from '../components/Loading';
import { ErrorAlert } from '../components/ErrorAlert';
import { EmptyState } from '../components/EmptyState';
import { Field } from '../components/Field';

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function CustomersPage() {
  const { data: customers, error, loading, reload } = useAsync(() => api.listCustomers(), []);
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [saveError, setSaveError] = useState<unknown>(null);
  const [saving, setSaving] = useState(false);

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    const errs: Record<string, string> = {};
    if (!name.trim()) errs.name = 'Name is required';
    if (!EMAIL_RE.test(email.trim())) errs.email = 'A valid email is required';
    setFieldErrors(errs);
    setSaveError(null);
    if (Object.keys(errs).length) return;
    setSaving(true);
    try {
      await api.createCustomer({ name: name.trim(), email: email.trim() });
      setName('');
      setEmail('');
      reload();
    } catch (err) {
      setSaveError(err);
      if (err instanceof ApiError) setFieldErrors(err.fieldErrors);
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <PageHeader title="Customers" />
      <div className="grid-2 grid-2-reverse">
        <section className="card">
          <div className="card-header">
            <h2>All customers</h2>
          </div>
          <ErrorAlert error={error} title="Could not load customers." onRetry={reload} />
          {loading && !customers ? (
            <Loading />
          ) : customers && customers.length > 0 ? (
            <div className="table-wrap">
              <table className="table">
                <thead>
                  <tr>
                    <th>Name</th>
                    <th>Email</th>
                    <th>Since</th>
                  </tr>
                </thead>
                <tbody>
                  {customers.map((c) => (
                    <tr key={c.id}>
                      <td data-label="Name">{c.name}</td>
                      <td data-label="Email">{c.email}</td>
                      <td data-label="Since">{formatDateTime(c.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : (
            !error && <EmptyState title="No customers yet" />
          )}
        </section>

        <form className="card form" onSubmit={onSubmit} noValidate aria-label="New customer">
          <div className="card-header">
            <h2>New customer</h2>
          </div>
          <Field label="Name" htmlFor="customer-name" error={fieldErrors.name}>
            <input id="customer-name" className="input" value={name} onChange={(e) => setName(e.target.value)} />
          </Field>
          <Field label="Email" htmlFor="customer-email" error={fieldErrors.email}>
            <input
              id="customer-email"
              className="input"
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
            />
          </Field>
          <ErrorAlert error={saveError} title="Could not create customer." />
          <div className="actions">
            <button type="submit" className="btn btn-primary" disabled={saving}>
              {saving ? 'Saving…' : 'Add customer'}
            </button>
          </div>
        </form>
      </div>
    </>
  );
}
