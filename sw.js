// Offline copy of the app. FILES (path -> sha-256) is filled in by build.py; a new list means a new version.
const V='98dfd52039',FILES={"index.html": "82a4606c519241e216ea8edcb18ddb84b17448852240b154621bc8390201b81c", "manifest.webmanifest": "097127ce8f0bed2a00214cf26e568caa19c09acc015143cc6f6ef1d141fd4bca", "icons/icon-192.png": "d4c48d447ad5afc68ea7d586a1125a96b5e0975dd821426f97b9075181692b70", "icons/icon-512.png": "c4291c7ac9159be02c08df0ca946e757e103797fb2e6c8fcd6483238c27ec6ed", "icons/apple-180.png": "1fd1966a10df6068fb54234caca1c2c1e616c37acf30bb00bf047e50809df251", "data/AM.json": "a92d5c84d0259e5781501e0b69c9df0cbb814ba941b93bf50e833b6868974553", "data/CM.json": "8834fb71b44b1fa3c578844c8b6b00d89ef8533c3035203d3de43a989b0661b1", "data/EL.json": "1c4df967e71284f8d818183e7f604f33a71b9bf3316243186296014254ddb9e6", "data/EM.json": "9be213e7ab629cc883a72585ca11caae16d228eac5945843e12f4a0ed0b5dd92", "data/EX.json": "3105e064ab898b7a31d76fff60e0ab3e62d49e24c4548c638d877328690a3381", "data/GA.json": "00c84df7eb0a0cd77dffdcf92a3fdf6aa80a4f5bcde9e7ea84c5297d55d05bea", "data/MP.json": "da6a6e295360d4811f63fac79e8cbd1f9d5df0e7dbe547673556b28ac7f5aeb7", "data/NP.json": "bbdf241bfad7721c470659950f8fb2d6c4f3ebd6792bb558b28f231d4931d594", "data/OP.json": "f26049ffe1f2ce52ba1ff1db080041b9ac6f0a602edbf4d6f15f8c37bda0be05", "data/QM.json": "b218302e1de504bdb71a57846763c9cc4ea5f87919aeda72a9da424ed956c417", "data/SS.json": "ef19cf6817dc471543c43d2c4fb8e808937b9bb557f6514ea9cfa2cc2b04383d", "data/TS.json": "e658d83970b03f5f55cd85b1d061e6c8717b363b39ad436b241950e8f35ca2a3", "data/glyphs.json": "e4f67105b203a5e793841ba85a080d8539d3fdfe8d9f63f57c7e5a83734fd4e6", "data/notes.json": "9753de6cf9edb5c7fc2ec80363bcaaf42788ec39eaf31b186d31be93e4cdfa4f"},NAME='jrf-'+V,BASE=new URL('./',self.location).pathname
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

// exam alerts: a background check where the browser offers one (installed Chrome and Edge)
const ALU='https://raw.githubusercontent.com/amith153/jrf-physics/alerts/alerts.json'
self.addEventListener('periodicsync',e=>{if(e.tag==='alerts')e.waitUntil((async()=>{
  const c=await caches.open('state-jrf'),s=await c.match('/al'),me=s?await s.json():null;if(!me||!me.on)return
  const r=await fetch(ALU,{cache:'no-cache'});if(!r.ok)return
  const j=await r.json(),n=j.alerts.filter(a=>me.ex.includes(a.exam)&&!me.seen.includes(a.id)).slice(0,3)
  for(const a of n)await self.registration.showNotification((({NET:'CSIR NET',TIFR:'TIFR GS',JAM:'IIT JAM',CUET:'CUET PG'})[a.exam]||a.exam)+' announcement',{body:a.title,icon:BASE+'icons/icon-192.png',tag:a.id})
  me.seen=j.alerts.map(a=>a.id);await c.put('/al',new Response(JSON.stringify(me)))})())})
self.addEventListener('notificationclick',e=>{e.notification.close();e.waitUntil(self.clients.openWindow(BASE+'#alerts'))})
