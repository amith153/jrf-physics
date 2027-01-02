// Offline copy of the app. FILES (path -> sha-256) is filled in by build.py; a new list means a new version.
const V='80cebc06d9',FILES={"index.html": "d84683d03dd34bb1110173416d0a3746ff15507633345971d48ec6308685b2e1", "manifest.webmanifest": "097127ce8f0bed2a00214cf26e568caa19c09acc015143cc6f6ef1d141fd4bca", "icons/icon-192.png": "d4c48d447ad5afc68ea7d586a1125a96b5e0975dd821426f97b9075181692b70", "icons/icon-512.png": "c4291c7ac9159be02c08df0ca946e757e103797fb2e6c8fcd6483238c27ec6ed", "icons/apple-180.png": "1fd1966a10df6068fb54234caca1c2c1e616c37acf30bb00bf047e50809df251", "data/AM.json": "3f27751b953cfbcd4464caa9b96eeb24160cccf208561592aeeac413d3258851", "data/CM.json": "a21298609fd63491d811244cdce2c069b7914b71ec42fad43601fdd9694e59da", "data/EL.json": "6c02877dcc725e70d05e62bc1f5885e1ef6ec24857a51ff87332b00ec21cf561", "data/EM.json": "3b768169ccfea04406f3fc68e2e0f1fb12fc11eed275eb0ca725ea72c490d116", "data/EX.json": "5ebdfaa83a53339a8dd41262a7dc95de2139d52629e1d21c8aa938076df298c8", "data/GA.json": "e6f82fdac7c41f1fcd8e4ffc8b0142cc2653931e28f88187bd45fd3aa6aecb1a", "data/MP.json": "cee4b806e321becf9f7bfa4409592108aa99e8a23f53de4434347032f7848e69", "data/NP.json": "da6d6848411230d6a34d99f507d267b4457437c1f81a637a2ebfd00bb6522f27", "data/OP.json": "5780d7ba2d00401005d67c877ff3f6e7e0390dc9dd57ddbcec4d681468d9a17e", "data/QM.json": "b51db86550c40ac919c53e7bfa5dffa5b94bee2feeae7f624b367c17646656d7", "data/SS.json": "3d8f90e2f91193335dea885d0a688f5a0c36bbf416810d601b6687136c82f054", "data/TS.json": "a9ca616f021eacb7f8ef8df754bcc8d19dfb1dea86ed5c1a5d16ad05cf5f1960", "data/glyphs.json": "ba2253deee7b3182b8b4fddde1b69b259433246767996c624f525f4da2f8c9bf", "data/notes.json": "79c15791981ff33cdb74121f7c37788e1e1bab1464a78cb5594760766dad5254"},NAME='jrf-'+V,BASE=new URL('./',self.location).pathname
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
  const j=await r.json(),n=j.alerts.filter(a=>me.ex.includes(a.exam)&&!/^app-/.test(a.id)&&!me.seen.includes(a.id)).slice(0,3)
  for(const a of n)await self.registration.showNotification((({NET:'CSIR NET',TIFR:'TIFR GS',JAM:'IIT JAM',CUET:'CUET PG'})[a.exam]||a.exam)+' announcement',{body:a.title,icon:BASE+'icons/icon-192.png',tag:a.id})
  try{const w=await (await fetch(BASE+'news.json',{cache:'no-cache'})).json();if(!w.app&&me.news&&w.v>me.news)await self.registration.showNotification('New version of JRF Physics',{body:w.title,icon:BASE+'icons/icon-192.png',tag:'new',data:'new'});me.news=w.v}catch(x){}
  me.seen=j.alerts.map(a=>a.id);await c.put('/al',new Response(JSON.stringify(me)))})())})
self.addEventListener('notificationclick',e=>{e.notification.close();e.waitUntil(self.clients.openWindow(BASE+(e.notification.data==='new'?'':'#alerts')))})
