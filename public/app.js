const messages = document.getElementById('messages');
const form = document.getElementById('chatForm');
const input = document.getElementById('prompt');
function copyButton(text){
  const c=document.createElement('button'); c.type='button'; c.className='copy'; c.textContent='Copy';
  c.onclick=async()=>{try{await navigator.clipboard.writeText(text);c.textContent='Copied ✓'}catch{c.textContent='Copy হয়নি'} setTimeout(()=>c.textContent='Copy',1500)};
  return c;
}
function codeBlock(title, code){
  const box=document.createElement('div'); box.className='code';
  const bar=document.createElement('div'); bar.className='code-bar';
  const label=document.createElement('span'); label.textContent=title||'code';
  const pre=document.createElement('pre'); pre.textContent=code;
  bar.append(label,copyButton(code)); box.append(bar,pre); return box;
}
const spoken=text=>text.replace(/```[\s\S]*?(```|$)/g,' কোডটা স্ক্রিনে দেওয়া আছে। ');
function addMessage(text, who) {
  const el = document.createElement('div');
  el.className = `msg ${who}`;
  const icon = document.createElement('div'); icon.className='msg-icon'; icon.textContent='R';
  const content=document.createElement('div'); content.className='msg-body';
  const name=document.createElement('b'); name.textContent=who==='user'?'তুমি':'RONI AI';
  content.append(name);
  // Text is only ever set with textContent, never as HTML.
  text.split('```').forEach((piece,i)=>{
    if(i%2){const nl=piece.indexOf('\n'); content.append(codeBlock(nl<0?'':piece.slice(0,nl).trim(), piece.slice(nl+1).replace(/\n$/,'')));}
    else if(piece.trim()){const p=document.createElement('p'); p.textContent=piece.trim(); content.append(p);}
  });
  if(who==='assistant' && text!=='লিখছে…'){
    const again=document.createElement('button'); again.type='button'; again.className='replay'; again.textContent='🔊 শুনুন';
    again.onclick=()=>{unlockAudio();speak(spoken(text))}; content.append(again);
  }
  el.append(icon,content); messages.append(el); messages.scrollTop=messages.scrollHeight;
  return el;
}

// PIN lock
let pin=''; try{pin=localStorage.getItem('roniPin')||''}catch{}
const lock=document.getElementById('lock');
async function api(path, body){
  const r=await fetch(path,{method:'POST',headers:{'Content-Type':'application/json','x-app-pin':encodeURIComponent(pin)},body:JSON.stringify(body)});
  const data=await r.json();
  if(r.status===401||r.status===429){lock.hidden=false; document.getElementById('lockError').textContent=r.status===429?data.error:''; throw new Error('locked');}
  return data;
}
document.getElementById('lockForm').addEventListener('submit',async e=>{
  e.preventDefault(); pin=document.getElementById('pin').value;
  try{await api('/api/unlock',{}); try{localStorage.setItem('roniPin',pin)}catch{} lock.hidden=true; document.getElementById('pin').value='';}
  catch{if(!document.getElementById('lockError').textContent)document.getElementById('lockError').textContent='PIN ঠিক হয়নি';}
});

// Coding mode and GitHub approval
let codeMode=false;
const codeBtn=document.getElementById('codeMode');
codeBtn.addEventListener('click',()=>{codeMode=!codeMode;codeBtn.classList.toggle('on',codeMode);input.placeholder=codeMode?'কী কোড লাগবে লিখো…':'এখানে তোমার নির্দেশ লিখো…'});
function addProposal(p){
  const card=document.createElement('div'); card.className='proposal';
  const title=document.createElement('b'); title.textContent=`${p.repo} / ${p.path}`;
  const info=document.createElement('p'); info.textContent=`${p.message} (আগে ${p.oldSize} অক্ষর, পরে ${p.content.length} অক্ষর)`;
  const yes=document.createElement('button'); yes.type='button'; yes.className='approve'; yes.textContent='✅ অনুমোদন করে push করো';
  const no=document.createElement('button'); no.type='button'; no.className='reject'; no.textContent='বাতিল';
  no.onclick=()=>card.remove();
  yes.onclick=async()=>{
    yes.disabled=true;
    try{const r=await api('/api/commit',p); if(r.ok){yes.textContent=`Push হয়েছে (${r.commit})`; no.remove();} else {yes.disabled=false; info.textContent='Push হয়নি: '+r.error;}}
    catch{yes.disabled=false;}
  };
  card.append(title,info,codeBlock('নতুন ফাইল',p.content),yes,no); messages.append(card); messages.scrollTop=messages.scrollHeight;
}

let history=[];
let busy=false;
async function ask(message){
  addMessage(message,'user');
  const wait=addMessage('লিখছে…','assistant');
  busy=true;
  let reply, proposals=[];
  try {
    const data=await api('/api/chat',{message,history,code:codeMode});
    reply=data.reply || 'উত্তর পাওয়া যায়নি।'; proposals=data.proposals||[];
    if(!/error \d|error timeout|সংযোগ করা যাচ্ছে না/.test(reply)) history=[...history,{role:'user',text:message},{role:'model',text:reply}].slice(-10);
  } catch(e) { reply=e.message==='locked'?'আগে PIN দাও, তারপর আবার পাঠাও।':'সার্ভারের সঙ্গে সংযোগ করা যাচ্ছে না। পরে আবার চেষ্টা করো।'; }
  busy=false; wait.remove(); addMessage(reply,'assistant'); proposals.forEach(addProposal);
  return reply;
}
form.addEventListener('submit', async e => {
  e.preventDefault(); const message=input.value.trim(); if(!message||busy)return;
  input.value=''; await ask(message);
});

// Reading replies aloud: Gemini voice first, the phone's own voice as backup
const voiceSelect=document.getElementById('voice');
try{voiceSelect.value=localStorage.getItem('roniVoice')||'Aoede'}catch{}
voiceSelect.addEventListener('change',()=>{try{localStorage.setItem('roniVoice',voiceSelect.value)}catch{} stopSpeaking(); unlockAudio(); speak('হ্যালো, আমার কণ্ঠ এমন শোনাবে।')});
let audioCtx=null, source=null, speakId=0;
function unlockAudio(){ // phones only allow sound after a tap
  const Ctx=window.AudioContext||window.webkitAudioContext;
  if(Ctx){audioCtx=audioCtx||new Ctx(); audioCtx.resume();}
}
function stopSpeaking(){
  speakId++;
  if(source){source.onended=null; try{source.stop()}catch{} source=null;}
  window.speechSynthesis&&speechSynthesis.cancel();
}
async function speak(text, done){
  stopSpeaking();
  const id=speakId, voice=voiceSelect.value;
  const clean=text.replace(/[*#`_]/g,'').trim();
  if(!clean){done&&done();return;}
  if(voice!=='phone' && audioCtx){
    try{
      const {audio}=await api('/api/tts',{text:clean,voice});
      if(id!==speakId)return;
      if(audio){
        const buffer=await audioCtx.decodeAudioData(Uint8Array.from(atob(audio),c=>c.charCodeAt(0)).buffer);
        if(id!==speakId)return;
        source=audioCtx.createBufferSource(); source.buffer=buffer; source.connect(audioCtx.destination);
        source.onended=()=>{source=null;done&&done()}; source.start(); return;
      }
    }catch{ if(id!==speakId)return; }
  }
  phoneSpeak(clean, voice, done);
}
function phoneSpeak(text, voice, done){
  const synth=window.speechSynthesis;
  if(!synth){done&&done();return;}
  const lang=/[\u0980-\u09FF]/.test(text)?'bn-BD':/[\u0900-\u097F]/.test(text)?'hi-IN':'en-US';
  const own=synth.getVoices().find(v=>v.lang.replace('_','-').startsWith(lang.slice(0,2)));
  // Short pieces: some phones cut off long speech.
  const parts=(text.match(/[^।.!?\n]+[।.!?]*/g)||[text]).filter(t=>t.trim());
  parts.forEach((part,i)=>{
    const u=new SpeechSynthesisUtterance(part); u.lang=lang; if(own)u.voice=own;
    if(voice==='Aoede'||voice==='Kore') u.pitch=1.35;
    if(i===parts.length-1) u.onend=u.onerror=()=>done&&done();
    synth.speak(u);
  });
}

// Call mode: listen, answer aloud, listen again
const Recognition=window.SpeechRecognition||window.webkitSpeechRecognition;
const callBtn=document.getElementById('call');
const callState=document.getElementById('callState');
let inCall=false, listener=null, turn=0;
function listen(){
  if(!inCall)return;
  const id=turn; let heard='';
  listener=new Recognition(); listener.lang='bn-BD'; listener.interimResults=false;
  listener.onresult=e=>{heard=e.results[0][0].transcript.trim()};
  listener.onerror=e=>{
    if(['not-allowed','service-not-allowed','audio-capture'].includes(e.error)){endCall();addMessage('মাইক্রোফোন ব্যবহার করা যাচ্ছে না। ব্রাউজারে মাইক্রোফোনের অনুমতি দাও।','assistant');}
  };
  listener.onend=async()=>{
    if(!inCall||id!==turn)return;
    if(!heard||busy){setTimeout(()=>{if(inCall&&id===turn)listen()},400);return;}
    callState.textContent='ভাবছি…';
    const reply=await ask(heard);
    if(!inCall||id!==turn)return;
    callState.textContent='বলছি…';
    speak(spoken(reply),()=>{if(inCall&&id===turn)listen()});
  };
  callState.textContent='শুনছি… বলো';
  listener.start();
}
function startCall(){
  unlockAudio();
  if(!Recognition){addMessage('এই ব্রাউজারে কল সমর্থিত নয়। Chrome-এ চেষ্টা করো।','assistant');return;}
  inCall=true; turn++; callBtn.textContent='⏹ কল কাটো'; callBtn.classList.add('on');
  callState.textContent='বলছি…';
  const id=turn;
  speak('হ্যালো, বলো।',()=>{if(inCall&&id===turn)listen()});
}
function endCall(){
  inCall=false; turn++; listener&&listener.abort(); stopSpeaking();
  callBtn.textContent='📞 কল করো'; callBtn.classList.remove('on'); callState.textContent='';
}
callBtn.addEventListener('click',()=>inCall?endCall():startCall());
document.getElementById('clear').addEventListener('click',()=>{endCall();history=[];messages.innerHTML='';addMessage('নতুন কথোপকথন শুরু হয়েছে। কী করতে চাও?','assistant')});
document.getElementById('newChat').addEventListener('click',()=>document.getElementById('clear').click());
fetch('/api/health').then(r=>r.json()).then(d=>{if(d.locked&&!pin)lock.hidden=false;document.getElementById('status').textContent=d.ok?'Connected':'Offline'}).catch(()=>{document.getElementById('status').textContent='Offline'});
const mic=document.getElementById('mic');
const SpeechRecognition=window.SpeechRecognition||window.webkitSpeechRecognition;
if(SpeechRecognition){const recognition=new SpeechRecognition();recognition.lang='bn-BD';recognition.interimResults=false;mic.addEventListener('click',()=>{recognition.start();mic.textContent='⏺'});recognition.onresult=e=>{input.value=e.results[0][0].transcript;mic.textContent='🎙';input.focus()};recognition.onerror=recognition.onend=()=>mic.textContent='🎙'}else{mic.title='এই ব্রাউজারে voice input সমর্থিত নয়';mic.addEventListener('click',()=>addMessage('এই ব্রাউজারে ভয়েস ইনপুট সমর্থিত নয়। Chrome-এ চেষ্টা করো।','assistant'))}
