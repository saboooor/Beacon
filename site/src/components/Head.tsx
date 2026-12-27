import { component$ } from '@qwik.dev/core';
import { useDocumentHead, useLocation } from '@qwik.dev/router';
import icon from '../../../docs/media/beacon-logo.png?w=96&format=webp';

export const RouterHead = component$(() => {
  const head = useDocumentHead();
  const { url } = useLocation();
  const origin = import.meta.env.VITE_SITE_ORIGIN;
  const noIndex = head.meta.some(
    (meta) => meta.name === 'robots' && meta.content?.includes('noindex')
  );
  const canonical =
    origin && !noIndex ? new URL(url.pathname, origin).href : undefined;
  const title = head.title || 'Beacon';
  const description = head.meta.find(
    (meta) => meta.name === 'description'
  )?.content;

  return (
    <>
      <title>{title}</title>
      <meta name="viewport" content="width=device-width, initial-scale=1" />
      <meta name="theme-color" content="#0b1019" />
      <meta property="og:type" content="website" />
      <meta property="og:site_name" content="Beacon" />
      <meta property="og:title" content={title} />
      {description && <meta property="og:description" content={description} />}
      <link rel="icon" type="image/webp" href={icon} />
      {canonical && (
        <>
          <link rel="canonical" href={canonical} />
          <meta property="og:url" content={canonical} />
        </>
      )}
      {head.meta.map((meta, index) => (
        <meta key={index} {...meta} />
      ))}
    </>
  );
});
