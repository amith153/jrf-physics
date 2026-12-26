// Offline copy of the app. FILES (path -> sha-256) is filled in by build.py; a new list means a new version.
const V='580a24ec03',FILES={"index.html": "1a5242afd63a8de54d8e70e9bc3a96baa0eacda4fb7edb6b4eadcbfe560c17f6", "manifest.webmanifest": "097127ce8f0bed2a00214cf26e568caa19c09acc015143cc6f6ef1d141fd4bca", "icons/icon-192.png": "3ab3831f9af9e4460da2253384bdc822004815739074ea6ebcc2e2e4d21c1dfb", "icons/icon-512.png": "72714cc06693d9a3349b67928620e4a16bf752674891862c69a4a9d7e7b497c6", "icons/apple-180.png": "84806707fd9c52f850fdfa996fe6b6ae53ee0b3a5966354b2c9c8349f4e22cb7", "data/AM.json": "a92d5c84d0259e5781501e0b69c9df0cbb814ba941b93bf50e833b6868974553", "data/CM.json": "8834fb71b44b1fa3c578844c8b6b00d89ef8533c3035203d3de43a989b0661b1", "data/EL.json": "1c4df967e71284f8d818183e7f604f33a71b9bf3316243186296014254ddb9e6", "data/EM.json": "9be213e7ab629cc883a72585ca11caae16d228eac5945843e12f4a0ed0b5dd92", "data/EX.json": "3105e064ab898b7a31d76fff60e0ab3e62d49e24c4548c638d877328690a3381", "data/GA.json": "00c84df7eb0a0cd77dffdcf92a3fdf6aa80a4f5bcde9e7ea84c5297d55d05bea", "data/MP.json": "da6a6e295360d4811f63fac79e8cbd1f9d5df0e7dbe547673556b28ac7f5aeb7", "data/NP.json": "bbdf241bfad7721c470659950f8fb2d6c4f3ebd6792bb558b28f231d4931d594", "data/OP.json": "f26049ffe1f2ce52ba1ff1db080041b9ac6f0a602edbf4d6f15f8c37bda0be05", "data/QM.json": "b218302e1de504bdb71a57846763c9cc4ea5f87919aeda72a9da424ed956c417", "data/SS.json": "ef19cf6817dc471543c43d2c4fb8e808937b9bb557f6514ea9cfa2cc2b04383d", "data/TS.json": "e658d83970b03f5f55cd85b1d061e6c8717b363b39ad436b241950e8f35ca2a3", "data/glyphs.json": "e4f67105b203a5e793841ba85a080d8539d3fdfe8d9f63f57c7e5a83734fd4e6", "data/notes.json": "b868cd728a25d16d7e9d1c1ae4928c42ed5e69acedf148cc2b0b4ba9fb2124ac"},NAME='jrf-'+V,BASE=new URL('./',self.location).pathname
const hex=b=>[...new Uint8Array(b)].map(x=>x.toString(16).padStart(2,'0')).join('')
const sha=async r=>hex(await crypto.subtle.digest('SHA-256',await r.clone().arrayBuffer()))
self.addEventListener('install',e=>e.waitUntil((async()=>{
  const c=await caches.open(NAME),old=await caches.keys()
  for(const [f,h] of Object.entries(FILES)){
    if(await c.match(BASE+f))continue
    let r=null
    for(const n of old){if(n===NAME||!n.startsWith('jrf-'))continue;const x=await (await caches.open(n)).match(BASE+f);if(x&&x.headers.get('x-sha')===h){r=x;break}}
    if(!r){const g=await fetch(BASE+f+'?h='+h.slice(0,12),{cache:'reload'});if(!g.ok)throw Error(f+' '+g.status);if(await sha(g)!==h)throw Error('not the new '+f+' yet');const H=new Headers({'content-type':g.headers.get('content-type')||'application/octet-stream','x-sha':h});r=new Response(await g.arrayBuffer(),{headers:H})}
    await c.put(BASE+f,r)
  }})()))
self.addEventListener('activate',e=>e.waitUntil((async()=>{for(const n of await caches.keys())if(n.startsWith('jrf-')&&n!==NAME)await caches.delete(n);await self.clients.claim()})()))
self.addEventListener('message',e=>{if(e.data==='now')self.skipWaiting()})
self.addEventListener('fetch',e=>{const u=new URL(e.request.url);if(e.request.method!=='GET'||u.origin!==self.location.origin||!u.pathname.startsWith(BASE))return
  let f=u.pathname.slice(BASE.length);if(f==='')f='index.html';if(!(f in FILES))return
  e.respondWith((async()=>{const r=await (await caches.open(NAME)).match(BASE+f);return r||fetch(e.request)})())})
