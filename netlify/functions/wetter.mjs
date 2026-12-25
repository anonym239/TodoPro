// Aktuelles Wetter von Open-Meteo. Der Ort kommt aus den Einstellungen oder grob aus der Internetverbindung.
// Gespeichert wird hier nichts.
const head = { 'access-control-allow-origin': '*', 'cache-control': 'private, max-age=600', 'content-type': 'application/json; charset=utf-8' };
const get = async u => { const r = await fetch(u, { signal: AbortSignal.timeout(6000) }); if (!r.ok) throw Error(r.status); return r.json(); };

export default async (req, context) => {
  const want = (new URL(req.url).searchParams.get('ort') || '').trim().slice(0, 60);
  try {
    let place;
    if (want) {
      const g = await get('https://geocoding-api.open-meteo.com/v1/search?count=1&language=de&name=' + encodeURIComponent(want));
      if (!g.results?.length) return new Response('{"fehler":"ort"}', { status: 404, headers: head });
      place = { ort: g.results[0].name, lat: g.results[0].latitude, lon: g.results[0].longitude };
    } else {
      const g = context.geo || {};
      if (typeof g.latitude !== 'number') return new Response('{"fehler":"standort"}', { status: 404, headers: head });
      place = { ort: g.city || '', lat: g.latitude, lon: g.longitude };
    }
    const w = await get(`https://api.open-meteo.com/v1/forecast?latitude=${place.lat.toFixed(2)}&longitude=${place.lon.toFixed(2)}&current=temperature_2m,weather_code,is_day,wind_speed_10m&daily=sunrise,sunset&timeformat=unixtime&timezone=auto&forecast_days=1`);
    return new Response(JSON.stringify({ ort: place.ort, grad: Math.round(w.current.temperature_2m), code: w.current.weather_code, tag: !!w.current.is_day, wind: Math.round(w.current.wind_speed_10m), auf: w.daily.sunrise[0] * 1000, unter: w.daily.sunset[0] * 1000 }), { headers: head });
  } catch {
    return new Response('{"fehler":"dienst"}', { status: 502, headers: head });
  }
};

export const config = { path: '/api/wetter', rateLimit: { windowLimit: 30, windowSize: 60, aggregateBy: ['ip', 'domain'] } };
