import { useMemo, useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { api } from '../api/client';
import { useAsync } from '../hooks';
import type { Customer, Product } from '../types';
import { formatCurrency, roundMoney } from '../utils/format';
import { PageHeader } from '../components/PageHeader';
import { Loading } from '../components/Loading';
import { ErrorAlert } from '../components/ErrorAlert';
import { EmptyState } from '../components/EmptyState';
import { Field } from '../components/Field';

interface Line {
  key: number;
  productId: string;
  quantity: number;
}

let lineSeq = 0;
const newLine = (): Line => ({ key: ++lineSeq, productId: '', quantity: 1 });

export function NewOrderPage() {
  const navigate = useNavigate();
  const data = useAsync(
    () => Promise.all([api.listCustomers(), api.listProducts()]).then(([customers, products]) => ({ customers, products })),
    [],
  );
  const [customerId, setCustomerId] = useState('');
  const [lines, setLines] = useState<Line[]>(() => [newLine()]);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<unknown>(null);
  const [validation, setValidation] = useState<string | null>(null);

  const customers: Customer[] = data.data?.customers ?? [];
  const products: Product[] = data.data?.products ?? [];
  const productById = useMemo(() => new Map(products.map((p) => [p.id, p])), [products]);

  const total = roundMoney(
    lines.reduce((sum, l) => {
      const p = productById.get(l.productId);
      return p ? sum + Number(p.price) * (l.quantity || 0) : sum;
    }, 0),
  );

  const updateLine = (key: number, patch: Partial<Line>) =>
    setLines((ls) => ls.map((l) => (l.key === key ? { ...l, ...patch } : l)));
  const removeLine = (key: number) => setLines((ls) => (ls.length > 1 ? ls.filter((l) => l.key !== key) : ls));
  const addLine = () => setLines((ls) => [...ls, newLine()]);

  const validate = (): string | null => {
    if (!customerId) return 'Please choose a customer.';
    const chosen = lines.filter((l) => l.productId);
    if (chosen.length === 0) return 'Add at least one product.';
    if (chosen.some((l) => !Number.isInteger(l.quantity) || l.quantity < 1)) return 'Quantities must be whole numbers ≥ 1.';
    const ids = chosen.map((l) => l.productId);
    if (new Set(ids).size !== ids.length) return 'Each product may only appear once; adjust the quantity instead.';
    return null;
  };

  const onSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setSubmitError(null);
    const v = validate();
    setValidation(v);
    if (v) return;
    setSubmitting(true);
    try {
      const order = await api.createOrder({
        customerId,
        items: lines.filter((l) => l.productId).map((l) => ({ productId: l.productId, quantity: l.quantity })),
      });
      navigate(`/orders/${order.id}`);
    } catch (err) {
      setSubmitError(err);
      setSubmitting(false);
    }
  };

  if (data.loading && !data.data) return <Loading />;
  if (data.error) return <ErrorAlert error={data.error} title="Could not load customers/products." onRetry={data.reload} />;

  if (customers.length === 0 || products.length === 0) {
    return (
      <>
        <PageHeader title="New order" />
        <EmptyState title="You need at least one customer and one product to place an order.">
          <div className="actions">
            <Link to="/customers" className="btn">
              Manage customers
            </Link>
            <Link to="/products" className="btn">
              Manage products
            </Link>
          </div>
        </EmptyState>
      </>
    );
  }

  return (
    <>
      <PageHeader title="New order" subtitle="Stock is reserved when the order is created." />
      <form className="card form" onSubmit={onSubmit} noValidate aria-label="New order">
        <Field label="Customer" htmlFor="customer">
          <select id="customer" className="input" value={customerId} onChange={(e) => setCustomerId(e.target.value)}>
            <option value="">Select a customer…</option>
            {customers.map((c) => (
              <option key={c.id} value={c.id}>
                {c.name} ({c.email})
              </option>
            ))}
          </select>
        </Field>

        <fieldset className="lines">
          <legend>Products</legend>
          {lines.map((l, idx) => {
            const p = productById.get(l.productId);
            const lineTotal = p ? roundMoney(Number(p.price) * (l.quantity || 0)) : 0;
            const overStock = p ? l.quantity > p.stockQuantity : false;
            return (
              <div className="line" key={l.key} data-testid="order-line">
                <div className="field line-product">
                  <label htmlFor={`product-${l.key}`}>Product {idx + 1}</label>
                  <select
                    id={`product-${l.key}`}
                    className="input"
                    value={l.productId}
                    onChange={(e) => updateLine(l.key, { productId: e.target.value })}
                  >
                    <option value="">Select a product…</option>
                    {products.map((prod) => (
                      <option key={prod.id} value={prod.id} disabled={prod.stockQuantity <= 0}>
                        {prod.name} — {formatCurrency(prod.price)} ({prod.stockQuantity} in stock)
                      </option>
                    ))}
                  </select>
                </div>
                <div className="field line-qty">
                  <label htmlFor={`qty-${l.key}`}>Quantity</label>
                  <input
                    id={`qty-${l.key}`}
                    className="input"
                    type="number"
                    min={1}
                    step={1}
                    value={Number.isNaN(l.quantity) ? '' : l.quantity}
                    onChange={(e) => updateLine(l.key, { quantity: e.target.valueAsNumber })}
                  />
                </div>
                <div className="line-total num" aria-label={`Line ${idx + 1} total`}>
                  {formatCurrency(lineTotal)}
                </div>
                <button
                  type="button"
                  className="btn btn-ghost btn-sm"
                  onClick={() => removeLine(l.key)}
                  disabled={lines.length === 1}
                  aria-label={`Remove line ${idx + 1}`}
                >
                  Remove
                </button>
                {overStock && (
                  <p className="field-warning line-warning">
                    Only {p!.stockQuantity} in stock — the server will reject this quantity.
                  </p>
                )}
              </div>
            );
          })}
          <button type="button" className="btn btn-sm" onClick={addLine}>
            + Add product
          </button>
        </fieldset>

        <div className="form-footer">
          <div className="total">
            <span className="muted">Order total</span>
            <strong data-testid="order-total">{formatCurrency(total)}</strong>
          </div>
          <div className="actions">
            <Link to="/orders" className="btn btn-ghost">
              Cancel
            </Link>
            <button type="submit" className="btn btn-primary" disabled={submitting}>
              {submitting ? 'Placing order…' : 'Place order'}
            </button>
          </div>
        </div>

        {validation && (
          <div className="alert alert-warning" role="alert">
            {validation}
          </div>
        )}
        <ErrorAlert error={submitError} title="Order could not be created." />
      </form>
    </>
  );
}
