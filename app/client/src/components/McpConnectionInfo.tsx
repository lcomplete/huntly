import { useTranslation } from 'react-i18next';

export default function McpConnectionInfo() {
  const { t } = useTranslation('settings');
  const endpoint = new URL('/', window.location.origin);
  const needsHttps = endpoint.protocol === 'http:' && !['localhost', '127.0.0.1', '[::1]'].includes(endpoint.hostname);
  if (needsHttps) {
    endpoint.hostname = 'localhost';
  }

  return (
    <div className="text-sm leading-relaxed text-slate-600">
      <p>{t(needsHttps ? 'mcpConnectLocal' : 'mcpConnect')}</p>
      <code className="block select-all bg-slate-50 rounded-md px-3 py-2 mt-2 break-all">{endpoint.href}</code>
    </div>
  );
}
