package com.phonecast.screen

object Viewer {
    const val HTML = """<!doctype html>
<html>
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>PhoneCast</title>
<style>
*{box-sizing:border-box}
html,body{margin:0;height:100%;background:#0e0e10;color:#f2f2f3;font-family:system-ui,-apple-system,"Segoe UI",Roboto,sans-serif;overflow:hidden}
.bar{height:54px;display:flex;align-items:center;gap:10px;padding:0 16px;background:#141417;border-bottom:1px solid #26262b}
.dot{width:10px;height:10px;border-radius:50%;background:#555}
.dot.on{background:#ff3b47;box-shadow:0 0 10px #ff3b47}
.mut{opacity:.6;font-size:13px}
.sp{flex:1}
.btn{display:inline-block;background:#1d1d22;color:#f2f2f3;border:1px solid #2c2c33;border-radius:999px;padding:7px 14px;font-size:13px;font-weight:600;cursor:pointer;user-select:none}
.btn:hover{border-color:#ff3b47}
.btn.on{background:#ff3b47;border-color:#ff3b47;color:#fff}
.wrap{height:calc(100% - 54px);display:flex}
.rail{width:64px;display:flex;flex-direction:column;gap:8px;align-items:center;padding:12px 6px;border-right:1px solid #26262b;background:#111114}
.rail .btn{width:50px;height:44px;border-radius:14px;padding:0;display:flex;align-items:center;justify-content:center;font-size:17px}
#stage{flex:1;position:relative;min-width:0;padding:14px;display:flex;align-items:center;justify-content:center}
#v{max-width:100%;max-height:calc(100vh - 82px);object-fit:contain;border-radius:16px;box-shadow:0 0 60px rgba(255,59,71,.2);touch-action:none;user-select:none;-webkit-user-drag:none;cursor:crosshair}
#ov{position:absolute;pointer-events:none;overflow:hidden;border-radius:16px}
.mk{position:absolute;transform:translate(-50%,-50%);min-width:26px;height:26px;padding:0 6px;border-radius:13px;background:rgba(255,59,71,.88);color:#fff;font-size:12px;font-weight:700;display:flex;align-items:center;justify-content:center;border:2px solid #fff}
.ring{position:absolute;transform:translate(-50%,-50%);border-radius:50%;border:2px dashed rgba(255,59,71,.9);background:rgba(255,59,71,.12);display:flex;align-items:center;justify-content:center;color:#fff;font-weight:700;font-size:12px}
#hint{position:absolute;left:50%;bottom:20px;transform:translateX(-50%);background:#ff3b47;color:#fff;padding:10px 18px;border-radius:999px;font-weight:700;font-size:14px;display:none;z-index:5;white-space:nowrap}
#warn{position:absolute;left:50%;top:14px;transform:translateX(-50%);background:#2a1215;border:1px solid #ff3b47;color:#ffd6d9;padding:9px 16px;border-radius:12px;font-size:13px;display:none;z-index:5;text-align:center}
.panel{width:340px;border-left:1px solid #26262b;background:#111114;padding:16px;overflow:auto;display:none}
.panel.open{display:block}
.panel h3{margin:0 0 4px;font-size:18px}
.panel p{margin:4px 0 12px;font-size:12px;opacity:.6;line-height:1.5}
.row{display:flex;align-items:center;gap:10px;padding:10px 12px;margin-bottom:8px;background:#1a1a1e;border:1px solid #26262b;border-radius:12px;font-size:13px}
.row b{background:#ff3b47;color:#fff;border-radius:8px;padding:3px 8px;font-size:12px;min-width:30px;text-align:center}
.row span.d{flex:1}
.row span.x{cursor:pointer;opacity:.6;padding:0 4px}
.row span.x:hover{opacity:1;color:#ff3b47}
.tools{display:flex;flex-wrap:wrap;gap:8px;margin:10px 0}
#wizbox{display:flex;flex-wrap:wrap;gap:8px;margin:8px 0}
textarea{width:100%;height:70px;background:#1a1a1e;color:#f2f2f3;border:1px solid #2c2c33;border-radius:10px;padding:8px;font-size:11px;font-family:monospace}
</style>
</head>
<body>
<div class="bar">
  <span class="dot" id="dot"></span>
  <b>Phone<span style="color:#ff3b47">Cast</span></b>
  <span class="mut" id="st">connecting...</span>
  <span class="sp"></span>
  <span class="btn on" id="bCtl" title="Send mouse and touch to the phone">Control</span>
  <span class="btn on" id="bType" title="Type on your keyboard into the phone">Typing</span>
  <span class="btn on" id="bMap" title="Use your key mapping">Key map</span>
  <span class="btn" id="bEdit">Edit keys</span>
  <span class="btn" id="bFs">Fullscreen</span>
</div>
<div class="wrap">
  <div class="rail">
    <span class="btn" data-k="back" title="Back">&#9664;</span>
    <span class="btn" data-k="home" title="Home">&#9679;</span>
    <span class="btn" data-k="recents" title="Recent apps">&#9632;</span>
    <span class="btn" data-k="notif" title="Notifications">&#9660;</span>
    <span class="btn" data-k="quick" title="Quick settings">&#9881;</span>
    <span class="btn" data-k="lock" title="Lock screen">&#128274;</span>
  </div>
  <div id="stage">
    <img id="v" alt="">
    <div id="ov"></div>
    <div id="warn">Control is off on the phone. Open Settings &rarr; Accessibility &rarr; PhoneCast and turn it on.</div>
    <div id="hint"></div>
  </div>
  <div class="panel" id="panel">
    <h3>Key mapping</h3>
    <p>Keys work while this page is focused. Hold a Tap key to hold the touch. Right-click = Back, middle-click = Home, mouse wheel = scroll.</p>
    <div class="tools">
      <span class="btn" id="aTap">+ Tap</span>
      <span class="btn" id="aSwipe">+ Swipe</span>
      <span class="btn" id="aAct">+ Action</span>
      <span class="btn" id="aPad">+ Joystick</span>
    </div>
    <div id="wizbox"></div>
    <div id="rows"></div>
    <div class="tools">
      <span class="btn" id="aExp">Export</span>
      <span class="btn" id="aImp">Import</span>
      <span class="btn" id="aRst">Reset</span>
    </div>
    <textarea id="json" placeholder="Export shows your mapping here. Paste a mapping and press Import."></textarea>
  </div>
</div>
<script>
(function(){
var K=new URLSearchParams(location.search).get('k')||'';
function g(i){return document.getElementById(i);}
var img=g('v'),st=g('st'),dot=g('dot'),ov=g('ov'),hint=g('hint'),warn=g('warn'),panel=g('panel'),rows=g('rows'),wizbox=g('wizbox'),stage=g('stage'),txt=g('json');
var ws=null,ctl=false,wsOpen=false,ctlOn=true,typeOn=true,mapOn=true,maps=[],pickCb=null,wiz=null,waitKey=false;
var ovW=0,ovH=0,LS='phonecast_keys_v1';
var ACTS={back:'Back',home:'Home',recents:'Recent apps',notif:'Notifications',quick:'Quick settings',lock:'Lock screen',shot:'Screenshot',power:'Power menu'};
var DIRS={up:'\u2191 Up',down:'\u2193 Down',left:'\u2190 Left',right:'\u2192 Right'};
var ARROW={up:'\u2191',down:'\u2193',left:'\u2190',right:'\u2192'};

function clamp(v){return v<0?0:(v>1?1:v);}
function f4(v){return String(Math.round(v*10000)/10000);}
function send(s){if(ws&&ws.readyState===1){ws.send(s);}}

/* ---------- video ---------- */
function startVideo(){img.src='/stream?k='+encodeURIComponent(K)+'&t='+Date.now();}
img.onload=function(){st.textContent='live';dot.className='dot on';layout();};
img.onerror=function(){st.textContent='reconnecting...';dot.className='dot';setTimeout(startVideo,1500);};

/* ---------- websocket ---------- */
function connect(){
  ws=new WebSocket('ws://'+location.host+'/ws?k='+encodeURIComponent(K));
  ws.onopen=function(){wsOpen=true;send('?');};
  ws.onmessage=function(e){ctl=(e.data==='c1');showWarn();};
  ws.onclose=function(){wsOpen=false;showWarn();setTimeout(connect,1000);};
  ws.onerror=function(){try{ws.close();}catch(x){}};
}
function showWarn(){warn.style.display=(wsOpen&&!ctl&&ctlOn)?'block':'none';}
setInterval(function(){send('?');},3000);

/* ---------- overlay layout ---------- */
function layout(){
  var r=img.getBoundingClientRect(),p=stage.getBoundingClientRect();
  ov.style.left=(r.left-p.left)+'px';ov.style.top=(r.top-p.top)+'px';
  ov.style.width=r.width+'px';ov.style.height=r.height+'px';
  var w=Math.round(r.width),h=Math.round(r.height);
  if(w!==ovW||h!==ovH){ovW=w;ovH=h;renderMarks();}
}
setInterval(layout,400);
window.addEventListener('resize',layout);

/* ---------- mouse / touch ---------- */
var active={},pend={},raf=0,lastWheel=0;
function pid(e){return e.pointerType==='mouse'?0:1+(e.pointerId%8);}
function pos(e){var r=img.getBoundingClientRect();return [clamp((e.clientX-r.left)/r.width),clamp((e.clientY-r.top)/r.height)];}
img.addEventListener('pointerdown',function(e){
  e.preventDefault();
  var p=pos(e);
  if(pickCb){var cb=pickCb;cb(p);return;}
  if(!ctlOn)return;
  if(e.pointerType==='mouse'&&e.button!==0){
    if(e.button===2)send('k,back');else if(e.button===1)send('k,home');
    return;
  }
  try{img.setPointerCapture(e.pointerId);}catch(x){}
  var id=pid(e);
  active[e.pointerId]=id;
  send('d,'+id+','+f4(p[0])+','+f4(p[1]));
});
function flush(){
  raf=0;
  for(var k in pend){var id=active[k];if(id!==undefined){send('m,'+id+','+f4(pend[k][0])+','+f4(pend[k][1]));}}
  pend={};
}
img.addEventListener('pointermove',function(e){
  if(active[e.pointerId]===undefined)return;
  pend[e.pointerId]=pos(e);
  if(!raf)raf=requestAnimationFrame(flush);
});
function endPtr(e){
  var id=active[e.pointerId];
  if(id===undefined)return;
  var p=pos(e);
  delete pend[e.pointerId];delete active[e.pointerId];
  send('u,'+id+','+f4(p[0])+','+f4(p[1]));
}
img.addEventListener('pointerup',endPtr);
img.addEventListener('pointercancel',endPtr);
img.addEventListener('contextmenu',function(e){e.preventDefault();});
img.addEventListener('dragstart',function(e){e.preventDefault();});
img.addEventListener('wheel',function(e){
  e.preventDefault();
  if(!ctlOn||pickCb)return;
  var now=Date.now();
  if(now-lastWheel<140)return;
  lastWheel=now;
  var p=pos(e),dx=0,dy=0;
  if(Math.abs(e.deltaY)>=Math.abs(e.deltaX)){dy=e.deltaY>0?-0.22:0.22;}else{dx=e.deltaX>0?-0.22:0.22;}
  send('s,'+f4(p[0])+','+f4(p[1])+','+dx+','+dy);
},{passive:false});

/* ---------- toolbar ---------- */
function toggle(id,get,set){
  var b=g(id);
  b.onclick=function(){set(!get());b.className=get()?'btn on':'btn';if(id==='bCtl'){showWarn();if(!ctlOn)releaseAll();}};
}
toggle('bCtl',function(){return ctlOn;},function(v){ctlOn=v;});
toggle('bType',function(){return typeOn;},function(v){typeOn=v;});
toggle('bMap',function(){return mapOn;},function(v){mapOn=v;if(!v)releaseAll();});
g('bEdit').onclick=function(){panel.className=(panel.className.indexOf('open')>=0)?'panel':'panel open';setTimeout(layout,50);};
g('bFs').onclick=function(){
  if(document.fullscreenElement){document.exitFullscreen();}else{document.documentElement.requestFullscreen();}
};
var rb=document.querySelectorAll('.rail .btn');
for(var i=0;i<rb.length;i++){(function(b){b.onclick=function(){if(ctlOn)send('k,'+b.getAttribute('data-k'));};})(rb[i]);}

/* ---------- key mapping engine ---------- */
var held={},padHeld={},padOn={};
function keysOf(m){return m.t==='pad'?m.keys:[m.key];}
function findMap(code){
  for(var i=0;i<maps.length;i++){if(keysOf(maps[i]).indexOf(code)>=0)return maps[i];}
  return null;
}
function padUpdate(m){
  var idx=maps.indexOf(m),id=80+idx,k=m.keys;
  var vx=(padHeld[k[3]]?1:0)-(padHeld[k[1]]?1:0),vy=(padHeld[k[2]]?1:0)-(padHeld[k[0]]?1:0);
  var asp=ovH>0?ovW/ovH:0.5;
  if(vx||vy){
    var n=Math.sqrt(vx*vx+vy*vy);vx/=n;vy/=n;
    var tx=clamp(m.x+vx*m.r),ty=clamp(m.y+vy*m.r*asp);
    if(!padOn[idx]){padOn[idx]=true;send('d,'+id+','+f4(m.x)+','+f4(m.y));}
    send('m,'+id+','+f4(tx)+','+f4(ty));
  }else if(padOn[idx]){
    padOn[idx]=false;send('u,'+id+','+f4(m.x)+','+f4(m.y));
  }
}
function mapDown(m,code){
  var idx=maps.indexOf(m);
  if(m.t==='tap'){held[code]=m;send('d,'+(20+idx)+','+f4(m.x)+','+f4(m.y));}
  else if(m.t==='act'){send('k,'+m.a);}
  else if(m.t==='pad'){held[code]=m;padHeld[code]=true;padUpdate(m);}
  else if(m.t==='swipe'){
    var id=60+idx,len=m.len||0.3,ex=m.x,ey=m.y,asp=ovH>0?ovW/ovH:0.5;
    if(m.dir==='left')ex=clamp(m.x-len);else if(m.dir==='right')ex=clamp(m.x+len);
    else if(m.dir==='up')ey=clamp(m.y-len*asp);else ey=clamp(m.y+len*asp);
    var mx=(m.x+ex)/2,my=(m.y+ey)/2;
    send('d,'+id+','+f4(m.x)+','+f4(m.y));
    setTimeout(function(){send('m,'+id+','+f4(mx)+','+f4(my));},30);
    setTimeout(function(){send('m,'+id+','+f4(ex)+','+f4(ey));},70);
    setTimeout(function(){send('u,'+id+','+f4(ex)+','+f4(ey));},110);
  }
}
function mapUp(m,code){
  if(!held[code])return;
  delete held[code];
  if(m.t==='tap'){send('u,'+(20+maps.indexOf(m))+','+f4(m.x)+','+f4(m.y));}
  else if(m.t==='pad'){delete padHeld[code];padUpdate(m);}
}
function releaseAll(){
  for(var c in held){mapUp(held[c],c);}
  held={};padHeld={};
}
function typing(){var a=document.activeElement;return a&&(a.tagName==='INPUT'||a.tagName==='TEXTAREA'||a.tagName==='SELECT');}
document.addEventListener('keydown',function(e){
  if(wiz){
    if(e.code==='Escape'){e.preventDefault();wizCancel();return;}
    if(waitKey){e.preventDefault();wizKey(e);}
    return;
  }
  if(typing()||!ctlOn)return;
  var m=mapOn?findMap(e.code):null;
  if(m){e.preventDefault();if(!e.repeat)mapDown(m,e.code);return;}
  if(!typeOn||e.ctrlKey||e.metaKey||e.altKey)return;
  if(e.key.length===1){e.preventDefault();send('t,'+e.key);}
  else if(e.key==='Backspace'){e.preventDefault();send('b');}
  else if(e.key==='Enter'){e.preventDefault();send('e');}
});
document.addEventListener('keyup',function(e){
  if(wiz||typing())return;
  var m=mapOn?findMap(e.code):null;
  if(m){e.preventDefault();mapUp(m,e.code);}
});
document.addEventListener('paste',function(e){
  if(typing()||!ctlOn||!typeOn)return;
  var t=e.clipboardData?e.clipboardData.getData('text'):'';
  if(t){e.preventDefault();send('t,'+t);}
});
window.addEventListener('blur',function(){releaseAll();send('x');});

/* ---------- mapping editor ---------- */
function kname(c){
  if(c.indexOf('Key')===0)return c.slice(3);
  if(c.indexOf('Digit')===0)return c.slice(5);
  if(c.indexOf('Numpad')===0)return 'Num'+c.slice(6);
  var m={ArrowUp:'\u2191',ArrowDown:'\u2193',ArrowLeft:'\u2190',ArrowRight:'\u2192',Escape:'Esc',Backquote:'`',Minus:'-',Equal:'=',BracketLeft:'[',BracketRight:']',Semicolon:';',Quote:"'",Comma:',',Period:'.',Slash:'/',Backslash:'\\',ShiftLeft:'Shift',ShiftRight:'Shift',ControlLeft:'Ctrl',ControlRight:'Ctrl',AltLeft:'Alt',AltRight:'Alt'};
  return m[c]||c;
}
function hintShow(t){hint.textContent=t;hint.style.display='block';}
function hintHide(){hint.style.display='none';}
function wizCancel(){wiz=null;pickCb=null;waitKey=false;wizbox.innerHTML='';hintHide();}
function startWiz(type){
  wizCancel();
  panel.className='panel open';
  wiz={type:type,step:0,d:{}};
  wizStep();
}
function choices(obj,cb){
  for(var k in obj){(function(k){
    var b=document.createElement('span');
    b.className='btn';b.textContent=obj[k];
    b.onclick=function(){cb(k);};
    wizbox.appendChild(b);
  })(k);}
}
function finish(m){wizCancel();addMap(m);}
function wizStep(){
  var w=wiz;
  wizbox.innerHTML='';pickCb=null;waitKey=false;
  if(!w)return;
  var T=w.type,s=w.step;
  if(T==='pad'){
    var names=['UP','LEFT','DOWN','RIGHT'];
    if(s<4){waitKey=true;hintShow('Press the key for '+names[s]+'  (Esc to cancel)');return;}
    hintShow('Click the centre of the joystick on the phone screen');
    pickCb=function(p){finish({t:'pad',keys:w.d.keys,x:p[0],y:p[1],r:0.12});};
    return;
  }
  if(s===0){waitKey=true;hintShow('Press the key you want to use  (Esc to cancel)');return;}
  if(T==='tap'){
    hintShow('Click on the phone screen where it should tap');
    pickCb=function(p){finish({t:'tap',key:w.d.key,x:p[0],y:p[1]});};
    return;
  }
  if(T==='act'){
    hintShow('Choose what this key does');
    choices(ACTS,function(a){finish({t:'act',key:w.d.key,a:a});});
    return;
  }
  if(T==='swipe'){
    if(s===1){
      hintShow('Choose the swipe direction');
      choices(DIRS,function(d){w.d.dir=d;w.step=2;wizStep();});
      return;
    }
    hintShow('Click on the phone screen where the swipe should start');
    pickCb=function(p){finish({t:'swipe',key:w.d.key,dir:w.d.dir,x:p[0],y:p[1],len:0.3});};
  }
}
function wizKey(e){
  var w=wiz;
  if(w.type==='pad'){w.d.keys=w.d.keys||[];w.d.keys.push(e.code);w.step++;}
  else{w.d.key=e.code;w.step=1;}
  wizStep();
}
function addMap(m){
  var nk=keysOf(m);
  maps=maps.filter(function(o){
    var ok=keysOf(o);
    for(var i=0;i<ok.length;i++){if(nk.indexOf(ok[i])>=0)return false;}
    return true;
  });
  maps.push(m);
  save();renderAll();
}
function describe(m){
  if(m.t==='tap')return 'Tap / hold on screen';
  if(m.t==='swipe')return 'Swipe '+ARROW[m.dir];
  if(m.t==='act')return ACTS[m.a]||m.a;
  return 'Joystick (move)';
}
function renderList(){
  rows.innerHTML='';
  maps.forEach(function(m,i){
    var r=document.createElement('div');r.className='row';
    var b=document.createElement('b');
    b.textContent=keysOf(m).map(kname).join(' ');
    var d=document.createElement('span');d.className='d';d.textContent=describe(m);
    var x=document.createElement('span');x.className='x';x.textContent='\u2715';
    x.onclick=function(){releaseAll();maps.splice(i,1);save();renderAll();};
    r.appendChild(b);r.appendChild(d);r.appendChild(x);
    rows.appendChild(r);
  });
  if(!maps.length){rows.textContent='No keys mapped yet.';}
}
function renderMarks(){
  ov.innerHTML='';
  maps.forEach(function(m){
    if(m.t==='act')return;
    var e=document.createElement('div');
    e.style.left=(m.x*100)+'%';e.style.top=(m.y*100)+'%';
    if(m.t==='pad'){
      var dia=Math.max(40,2*m.r*ovW);
      e.className='ring';e.style.width=dia+'px';e.style.height=dia+'px';
      e.textContent=m.keys.map(kname).join('');
    }else{
      e.className='mk';
      e.textContent=kname(m.key)+(m.t==='swipe'?' '+ARROW[m.dir]:'');
    }
    ov.appendChild(e);
  });
}
function renderAll(){renderList();renderMarks();}
function defaults(){
  return [{t:'act',key:'Escape',a:'back'},{t:'act',key:'Home',a:'home'},{t:'act',key:'End',a:'recents'}];
}
function save(){try{localStorage.setItem(LS,JSON.stringify(maps));}catch(x){}}
function load(){
  try{var s=localStorage.getItem(LS);if(s){var a=JSON.parse(s);if(Array.isArray(a)){maps=a;return;}}}catch(x){}
  maps=defaults();
}
g('aTap').onclick=function(){startWiz('tap');};
g('aSwipe').onclick=function(){startWiz('swipe');};
g('aAct').onclick=function(){startWiz('act');};
g('aPad').onclick=function(){startWiz('pad');};
g('aExp').onclick=function(){txt.value=JSON.stringify(maps);txt.select();};
g('aImp').onclick=function(){
  try{var a=JSON.parse(txt.value);if(Array.isArray(a)){releaseAll();maps=a;save();renderAll();}}catch(x){txt.value='Could not read that JSON';}
};
g('aRst').onclick=function(){releaseAll();maps=defaults();save();renderAll();};

load();renderAll();startVideo();connect();
})();
</script>
</body>
</html>
"""
}
