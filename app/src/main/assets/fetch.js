// Runs inside a hidden WebView on https://www.instagram.com, so requests are same-origin,
// carry the WebView's cookies, and have a genuine Chromium TLS fingerprint (Instagram
// rejects plain HTTP clients for the logged-out endpoints).
// Mirrors yt-dlp's Instagram extractor. Reports back through the `Reshare` JS interface:
// Reshare.done(<media JSON>) or Reshare.fail(<reason>).
async function reshareFetch(code, pk, loggedIn) {
  const APP_ID = '936619743392459'; // Instagram web app
  const cookie = name => (document.cookie.match('(?:^|; )' + name + '=([^;]*)') || [])[1];
  const api = { 'X-IG-App-ID': APP_ID, 'X-ASBD-ID': '359341', 'X-IG-WWW-Claim': '0', 'Accept': '*/*' };
  const get = (url, headers) => fetch(url, { headers: headers || {}, credentials: 'include' });

  // Depth-first search for `key` in parsed JSON.
  const find = (node, key) => {
    if (!node || typeof node !== 'object') return undefined;
    if (Object.prototype.hasOwnProperty.call(node, key)) return node[key];
    for (const v of Object.values(node)) {
      const hit = find(v, key);
      if (hit !== undefined) return hit;
    }
    return undefined;
  };
  const ok = media => { Reshare.done(JSON.stringify(media)); return true; };

  try {
    // 1. Logged in: the private API, which also works for private accounts you follow.
    if (loggedIn) {
      try {
        const r = await get(`/api/v1/media/${pk}/info/`, { ...api, 'X-CSRFToken': cookie('csrftoken') || '' });
        if (r.ok && !/\/accounts\/login/.test(r.url)) {
          const j = await r.json();
          if (j.items && j.items[0]) return ok(j.items[0]);
        }
      } catch (e) { /* session expired: fall through to logged-out */ }
    }

    // 2. Logged out: the GraphQL query instagram.com itself uses, with the page's LSD token.
    const home = await (await get('/')).text();
    let lsd = (home.match(/"LSD",\[\],\{"token":"([^"]+)"/) || [])[1];
    if (!lsd) {
      try {
        const m = home.match(/<script[^>]*id="__eqmc"[^>]*>([\s\S]*?)<\/script>/);
        lsd = m && JSON.parse(m[1]).l;
      } catch (e) { /* no token */ }
    }
    let ruling = {};
    try {
      ruling = await (await get(`/api/v1/web/get_ruling_for_content/?content_type=MEDIA&target_id=${pk}`, api)).json();
    } catch (e) { /* optional */ }

    if (lsd) {
      const name = 'PolarisLoggedOutDesktopWWWPostRootContentQuery';
      const headers = {
        ...api,
        'X-FB-Friendly-Name': name,
        'X-FB-LSD': lsd,
        'X-Requested-With': 'XMLHttpRequest',
        'Content-Type': 'application/x-www-form-urlencoded',
      };
      const csrf = cookie('csrftoken');
      if (csrf && ruling.status === 'ok') headers['X-CSRFToken'] = csrf;
      const body = new URLSearchParams({
        lsd,
        fb_api_caller_class: 'RelayModern',
        fb_api_req_friendly_name: name,
        server_timestamps: 'true',
        variables: JSON.stringify({ media_id: pk }),
        doc_id: '27130156389949648',
      });
      try {
        const j = await (await fetch('/api/graphql', { method: 'POST', headers, body, credentials: 'include' })).json();
        const media = j && j.data && j.data.xig_polaris_media && j.data.xig_polaris_media.if_not_gated_logged_out;
        if (media) return ok(media);
      } catch (e) { /* try the page */ }
    }

    // 3. The post page embeds the same data in <script data-sjs> blobs.
    const r = await get(`/p/${code}/`);
    if (/\/accounts\/login/.test(r.url)) return Reshare.fail('login');
    const doc = new DOMParser().parseFromString(await r.text(), 'text/html');
    for (const s of doc.querySelectorAll('script[data-sjs]')) {
      try {
        const polaris = find(JSON.parse(s.textContent), 'xig_polaris_media');
        if (polaris && polaris.if_not_gated_logged_out) return ok(polaris.if_not_gated_logged_out);
      } catch (e) { /* next blob */ }
    }

    const why = [ruling.title, ruling.description].filter(Boolean).join(': ');
    Reshare.fail(why || 'empty');
  } catch (e) {
    Reshare.fail('script error: ' + e);
  }
}
