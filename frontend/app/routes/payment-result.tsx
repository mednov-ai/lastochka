import { useLoaderData, type LoaderFunctionArgs, type MetaFunction } from 'react-router';
import type { components } from '../api/schema';
export { headers } from './payment-test-return';

type Result = components['schemas']['PaymentResult'];

export async function loader({ params, request }: LoaderFunctionArgs) {
  const url = new URL(request.url);
  const step = Number(url.searchParams.get('wait') || 0);
  const wait = Number.isSafeInteger(step) && step >= 0 ? step : 0;
  const next = wait < 12 ? '?wait=' + (wait + 1) : null;
  const environment = url.pathname.includes('/test/return/') ? 'TEST' : 'PRODUCTION';
  const unknown = { result: null, pending: false, next: null };
  if (!/^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/i.test(params.token ?? '')) return unknown;
  const backend = process.env.BACKEND_INTERNAL_URL ?? 'http://127.0.0.1:8080/lastochka';
  try {
    const response = await fetch(backend + '/api/v1/public/payments/result/' + params.token, {
      signal: AbortSignal.timeout(4000),
      cache: 'no-store',
      redirect: 'error',
    });
    if (response.status === 404) return unknown;
    if (!response.ok) throw new Error();
    const result: Result = await response.json();
    if (!result || result.environment !== environment) return unknown;
    const pending = !['PAID', 'CANCELLED', 'DECLINED'].includes(result.state ?? '');
    return { result, pending, next: pending ? next : null };
  } catch {
    return { result: null, pending: true, next };
  }
}

export const meta: MetaFunction<typeof loader> = ({ loaderData }) => [
  { title: 'Результат оплаты — Ласточка' },
  { name: 'referrer', content: 'no-referrer' },
  { name: 'robots', content: 'noindex, nofollow' },
  ...(loaderData?.next ? [{ httpEquiv: 'refresh', content: '5;url=' + loaderData.next }] : []),
];

export default function PaymentResultPage() {
  const { result, pending, next } = useLoaderData<typeof loader>();
  const paid = result?.state === 'PAID';
  let title = 'Результат оплаты недоступен';
  if (paid)
    title =
      result.environment === 'TEST' ? 'Тестовая оплата прошла успешно' : 'Оплата прошла успешно';
  else if (pending) title = next ? 'Проверяем оплату…' : 'Ожидаем подтверждения банка';
  else if (result?.state === 'CANCELLED') title = 'Оплата отменена';
  else if (result?.state === 'DECLINED') title = 'Банк отклонил оплату';
  return (
    <main id="main" className="page payment-result">
      <img
        src={import.meta.env.BASE_URL + 'images/logo-turquoise.svg'}
        alt="Ласточка"
        width="154"
        height="50"
      />
      <h1>{title}</h1>
      {paid && result.amountMinor != null && (
        <>
          <p>Вы оплатили: {result.purpose}</p>
          <strong>
            {(result.amountMinor / 100).toLocaleString('ru-RU', {
              style: 'currency',
              currency: 'RUB',
            })}
          </strong>
        </>
      )}
      {pending && !next && (
        <a className="button light" href="?wait=0">
          Проверить ещё раз
        </a>
      )}
      {!result && !pending && <p>Уточните результат у администратора студии.</p>}
      <a href={import.meta.env.BASE_URL} rel="noreferrer">
        На главную
      </a>
    </main>
  );
}
