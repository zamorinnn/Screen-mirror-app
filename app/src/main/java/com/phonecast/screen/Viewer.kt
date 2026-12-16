package com.phonecast.screen

object Viewer {
    const val HTML = """<!doctype html>
<html>
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>PhoneCast</title>
<style>
html,body{margin:0;height:100%;background:#0e0e10;color:#f2f2f3;font-family:system-ui,sans-serif}
.bar{position:fixed;top:0;left:0;right:0;display:flex;gap:12px;align-items:center;padding:12px 20px;background:rgba(14,14,16,.88);z-index:2}
.dot{width:10px;height:10px;border-radius:50%;background:#ff3b47}
.sp{flex:1}
button{background:#ff3b47;color:#fff;border:0;border-radius:999px;padding:9px 20px;font-weight:600;font-size:14px;cursor:pointer}
main{height:100%;box-sizing:border-box;padding:64px 16px 16px;display:flex;align-items:center;justify-content:center}
img{max-height:100%;max-width:100%;object-fit:contain;border-radius:20px;box-shadow:0 0 70px rgba(255,59,71,.25)}
</style>
</head>
<body>
<div class="bar"><span class="dot"></span><b>PhoneCast</b><span id="st" style="opacity:.6">connecting...</span><span class="sp"></span><button id="fs">Fullscreen</button></div>
<main><img id="v" alt=""></main>
<script>
var k=new URLSearchParams(location.search).get('k')||'';
var v=document.getElementById('v'),st=document.getElementById('st');
function start(){v.src='/stream?k='+encodeURIComponent(k)+'&t='+Date.now();}
v.onload=function(){st.textContent='live';};
v.onerror=function(){st.textContent='reconnecting...';setTimeout(start,1500);};
document.getElementById('fs').onclick=function(){
  if(document.fullscreenElement){document.exitFullscreen();}
  else{document.documentElement.requestFullscreen();}
};
start();
</script>
</body>
</html>"""
}
