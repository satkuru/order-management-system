import { ApiError, errorMessage } from '../api/client';

interface Props {
  error: unknown;
  title?: string;
  onRetry?: () => void;
}

export function ErrorAlert({ error, title, onRetry }: Props) {
  if (!error) return null;
  const fieldErrors = error instanceof ApiError ? Object.entries(error.fieldErrors) : [];
  return (
    <div className="alert alert-error" role="alert">
      <div className="alert-body">
        {title && <strong className="alert-title">{title}</strong>}
        <span>{errorMessage(error)}</span>
        {fieldErrors.length > 0 && (
          <ul className="alert-list">
            {fieldErrors.map(([field, msg]) => (
              <li key={field}>
                <code>{field}</code>: {msg}
              </li>
            ))}
          </ul>
        )}
      </div>
      {onRetry && (
        <button type="button" className="btn btn-sm" onClick={onRetry}>
          Retry
        </button>
      )}
    </div>
  );
}
