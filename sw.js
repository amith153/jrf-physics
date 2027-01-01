// Offline copy of the app. FILES (path -> sha-256) is filled in by build.py; a new list means a new version.
const V='01b2191cc2',FILES={"index.html": "65a80b8f64f530da349be5b49e749ae9ce6d88ff84e34abf1dcbd30cd78e0c65", "manifest.webmanifest": "097127ce8f0bed2a00214cf26e568caa19c09acc015143cc6f6ef1d141fd4bca", "icons/icon-192.png": "d4c48d447ad5afc68ea7d586a1125a96b5e0975dd821426f97b9075181692b70", "icons/icon-512.png": "c4291c7ac9159be02c08df0ca946e757e103797fb2e6c8fcd6483238c27ec6ed", "icons/apple-180.png": "1fd1966a10df6068fb54234caca1c2c1e616c37acf30bb00bf047e50809df251", "data/AM.json": "56f61d0b9f900913c403fc4221f931ae1de0c22f48ab9f409e4b793a9f251829", "data/CM.json": "aaddd58c6baf2fe5e0cb827888dfe660e7a63b7944c37d0cd18862a29418ff63", "data/EL.json": "a777e23d1a12c19d3879eabd7256251e2596a1f7b33ef3ddf3592fbaea0d912a", "data/EM.json": "79eb7af5c6c5afb752c0a2e4856666b5e4cf563423d57bb979efe45ab8db504c", "data/EX.json": "50adeb1037664892a6c748bdba77cf3034b0b367c267c7180e63ecf485e19365", "data/GA.json": "c46bec0c431484ffcc696e367d7fa2987cb822fa65b9f1d3f2c15db4bc0fdf10", "data/MP.json": "2bdf50310b15bbeff45cf8d21058421ea6ae67642b2d20f0b91e3d03ef2b6b64", "data/NP.json": "a1085da72eeaa8219a3f4aeb281aabcb1a8163fcf2063769442ec066a5c37bab", "data/OP.json": "eb62e03251e14723c1fc5c5c59d8ba1fe3eb14d2313b4364b327c58c4240476c", "data/QM.json": "29aab855e1c719382c843eb91f21d3828e04d8d3c6fa54f03a9fa03b07e216be", "data/SS.json": "919d32b3a9de3dad0da255e787c61ed4be69289d2f1670739fc76d2f90d929c3", "data/TS.json": "403cd88f9ef9b142307e813ed57d42ed3f49b15b13ae0c163a9b88dc8be13c42", "data/glyphs.json": "397183b27414a453c739c6b3eacdf25aca544f64e2a609e4a2cb44cbc2149ec1", "data/notes.json": "9753de6cf9edb5c7fc2ec80363bcaaf42788ec39eaf31b186d31be93e4cdfa4f"},NAME='jrf-'+V,BASE=new URL('./',self.location).pathname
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
