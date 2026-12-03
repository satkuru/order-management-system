import { useState, type FormEvent } from 'react';
import { ApiError, api } from '../api/client';
import { useAsync } from '../hooks';
import type { Product, ProductRequest } from '../types';
import { formatCurrency } from '../utils/format';
import { PageHeader } from '../components/PageHeader';
import { Loading } from '../components/Loading';
import { ErrorAlert } from '../components/ErrorAlert';
import { EmptyState } from '../components/EmptyState';
import { Field } from '../components/Field';

interface FormState {
  sku: string;
  name: string;
  price: string;
  stockQuantity: string;
}

const emptyForm: FormState = { sku: '', name: '', price: '', stockQuantity: '0' };

function toForm(p: Product): FormState {
  return { sku: p.sku, name: p.name, price: String(p.price), stockQuantity: String(p.stockQuantity) };
}

function validate(f: FormState): Record<string, string> {
  const errs: Record<string, string> = {};
  if (!f.sku.trim()) errs.sku = 'SKU is required';
  if (!f.name.trim()) errs.name = 'Name is required';
  const price = Number(f.price);
  if (f.price.trim() === '' || !Number.isFinite(price) || price < 0) errs.price = 'Price must be a number ≥ 0';
  const stock = Number(f.stockQuantity);
  if (f.stockQuantity.trim() === '' || !Number.isInteger(stock) || stock < 0)
    errs.stockQuantity = 'Stock must be a whole number ≥ 0';
  return errs;
}

export function ProductsPage() {
  const { data: products, error, loading, reload } = useAsync(() => api.listProducts(), []);
  const [editing, setEditing] = useState<Product | null>(null);
  const [open, setOpen] = useState(false);
  const [form, setForm] = useState<FormState>(emptyForm);
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [saveError, setSaveError] = useState<unknown>(null);
  const [saving, setSaving] = useState(false);

  const startCreate = () => {
    setEditing(null);
    setForm(emptyForm);
    setFieldErrors({});
    setSaveError(null);
    setOpen(true);
  };
  const startEdit = (p: Product) => {
    setEditing(p);
    setForm(toForm(p));
    setFieldErrors({});
    setSaveError(null);
    setOpen(true);
  };
  const close = () => {
    setOpen(false);
    setEditing(null);
  };

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    const errs = validate(form);
    setFieldErrors(errs);
    setSaveError(null);
    if (Object.keys(errs).length) return;
    const body: ProductRequest = {
      sku: form.sku.trim(),
      name: form.name.trim(),
      price: Number(form.price),
      stockQuantity: Number(form.stockQuantity),
    };
    setSaving(true);
    try {
      if (editing) await api.updateProduct(editing.id, body);
      else await api.createProduct(body);
      close();
      reload();
    } catch (err) {
      setSaveError(err);
      if (err instanceof ApiError) setFieldErrors(err.fieldErrors);
    } finally {
      setSaving(false);
    }
  };

  const set = (k: keyof FormState) => (e: { target: { value: string } }) => setForm((f) => ({ ...f, [k]: e.target.value }));

  return (
    <>
      <PageHeader
        title="Products"
        subtitle="Catalogue and stock levels"
        actions={
          !open && (
            <button type="button" className="btn btn-primary" onClick={startCreate}>
              New product
            </button>
          )
        }
      />

      {open && (
        <form className="card form" onSubmit={onSubmit} noValidate aria-label={editing ? 'Edit product' : 'New product'}>
          <div className="card-header">
            <h2>{editing ? `Edit ${editing.name}` : 'New product'}</h2>
          </div>
          <div className="form-grid">
            <Field label="SKU" htmlFor="sku" error={fieldErrors.sku}>
              <input id="sku" className="input" value={form.sku} onChange={set('sku')} autoFocus />
            </Field>
            <Field label="Name" htmlFor="name" error={fieldErrors.name}>
              <input id="name" className="input" value={form.name} onChange={set('name')} />
            </Field>
            <Field label="Price" htmlFor="price" error={fieldErrors.price}>
              <input id="price" className="input" type="number" min={0} step="0.01" value={form.price} onChange={set('price')} />
            </Field>
            <Field label="Stock quantity" htmlFor="stockQuantity" error={fieldErrors.stockQuantity}>
              <input
                id="stockQuantity"
                className="input"
                type="number"
                min={0}
                step={1}
                value={form.stockQuantity}
                onChange={set('stockQuantity')}
              />
            </Field>
          </div>
          <ErrorAlert error={saveError} title="Could not save product." />
          <div className="actions">
            <button type="button" className="btn btn-ghost" onClick={close}>
              Cancel
            </button>
            <button type="submit" className="btn btn-primary" disabled={saving}>
              {saving ? 'Saving…' : editing ? 'Save changes' : 'Create product'}
            </button>
          </div>
        </form>
      )}

      <ErrorAlert error={error} title="Could not load products." onRetry={reload} />
      <section className="card">
        {loading && !products ? (
          <Loading />
        ) : products && products.length > 0 ? (
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th>SKU</th>
                  <th>Name</th>
                  <th className="num">Price</th>
                  <th className="num">Stock</th>
                  <th aria-label="Actions" />
                </tr>
              </thead>
              <tbody>
                {products.map((p) => (
                  <tr key={p.id}>
                    <td data-label="SKU" className="mono">
                      {p.sku}
                    </td>
                    <td data-label="Name">{p.name}</td>
                    <td data-label="Price" className="num">
                      {formatCurrency(p.price)}
                    </td>
                    <td data-label="Stock" className="num">
                      <span className={p.stockQuantity === 0 ? 'text-danger' : p.stockQuantity < 5 ? 'text-warning' : ''}>
                        {p.stockQuantity}
                      </span>
                    </td>
                    <td className="row-actions">
                      <button type="button" className="btn btn-sm" onClick={() => startEdit(p)} aria-label={`Edit ${p.name}`}>
                        Edit
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : (
          !error && <EmptyState title="No products yet">Create a product to start taking orders.</EmptyState>
        )}
      </section>
    </>
  );
}
