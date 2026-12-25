import { getStore } from '@netlify/blobs';

// Löscht jeden Tag geteilte Listen, die älter als 30 Tage sind
export default async () => {
  const store = getStore('listen');
  const { blobs } = await store.list();
  for (const { key } of blobs) {
    const m = await store.getMetadata(key);
    if (!m || Date.now() - m.metadata.at > 30 * 864e5) await store.delete(key);
  }
};

export const config = { schedule: '@daily' };
