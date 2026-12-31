const messages = document.getElementById('messages');
const form = document.getElementById('chatForm');
const input = document.getElementById('prompt');
function addMessage(text, who) {
  const el = document.createElement('div');
  el.className = `msg ${who}`;
  const icon = document.createElement('div'); icon.className='msg-icon'; icon.textContent=who==='user'?'R':'R';
  const content=document.createElement('div');
  const name=document.createElement('b'); name.textContent=who==='user'?'তুমি':'RONI AI';
  const p=document.createElement('p'); p.textContent=text;
  content.append(name,p);
  if(who==='assistant' && text!=='লিখছে…'){
    const again=document.createElement('button'); again.type='button'; again.className='replay'; again.textContent='🔊 শুনুন';
    again.onclick=()=>speak(p.textContent); content.append(again);
  }
  el.append(icon,content); messages.append(el); messages.scrollTop=messages.scrollHeight;
  return el;
}
let history=[];
let busy=false;
async function ask(message){
  addMessage(message,'user');
  const wait=addMessage('লিখছে…','assistant');
  busy=true;
  let reply;
  try {
    const r=await fetch('/api/chat',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({message,history})});
    reply=(await r.json()).reply || 'উত্তর পাওয়া যায়নি।';
    if(!/error \d|error timeout|সংযোগ করা যাচ্ছে না/.test(reply)) history=[...history,{role:'user',text:message},{role:'model',text:reply}].slice(-10);
  } catch { reply='সার্ভারের সঙ্গে সংযোগ করা যাচ্ছে না। পরে আবার চেষ্টা করো।'; }
  busy=false; wait.remove(); addMessage(reply,'assistant');
  return reply;
}
form.addEventListener('submit', async e => {
  e.preventDefault(); const message=input.value.trim(); if(!message||busy)return;
  input.value=''; await ask(message);
});

// Reading replies aloud
function speak(text, done){
  const synth=window.speechSynthesis;
  if(!synth){done&&done();return;}
  synth.cancel();
  const lang=/[\u0980-\u09FF]/.test(text)?'bn-BD':/[\u0900-\u097F]/.test(text)?'hi-IN':'en-US';
  const voice=synth.getVoices().find(v=>v.lang.replace('_','-').startsWith(lang.slice(0,2)));
  // Short pieces: some phones cut off long speech.
  const parts=(text.replace(/[*#`_]/g,'').match(/[^।.!?\n]+[।.!?]*/g)||[text]).filter(t=>t.trim());
  if(!parts.length){done&&done();return;}
  parts.forEach((part,i)=>{
    const u=new SpeechSynthesisUtterance(part); u.lang=lang; if(voice)u.voice=voice;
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
    speak(reply,()=>{if(inCall&&id===turn)listen()});
  };
  callState.textContent='শুনছি… বলো';
  listener.start();
}
function startCall(){
  if(!Recognition){addMessage('এই ব্রাউজারে কল সমর্থিত নয়। Chrome-এ চেষ্টা করো।','assistant');return;}
  inCall=true; turn++; callBtn.textContent='⏹ কল কাটো'; callBtn.classList.add('on');
  callState.textContent='বলছি…';
  const id=turn;
  speak('হ্যালো, বলো।',()=>{if(inCall&&id===turn)listen()});
}
function endCall(){
  inCall=false; turn++; listener&&listener.abort(); window.speechSynthesis&&speechSynthesis.cancel();
  callBtn.textContent='📞 কল করো'; callBtn.classList.remove('on'); callState.textContent='';
}
callBtn.addEventListener('click',()=>inCall?endCall():startCall());
document.getElementById('clear').addEventListener('click',()=>{endCall();history=[];messages.innerHTML='';addMessage('নতুন কথোপকথন শুরু হয়েছে। কী করতে চাও?','assistant')});
document.getElementById('newChat').addEventListener('click',()=>document.getElementById('clear').click());
fetch('/api/health').then(r=>r.json()).then(d=>{document.getElementById('status').textContent=d.ok?'Connected':'Offline'}).catch(()=>{document.getElementById('status').textContent='Offline'});
const mic=document.getElementById('mic');
const SpeechRecognition=window.SpeechRecognition||window.webkitSpeechRecognition;
if(SpeechRecognition){const recognition=new SpeechRecognition();recognition.lang='bn-BD';recognition.interimResults=false;mic.addEventListener('click',()=>{recognition.start();mic.textContent='⏺'});recognition.onresult=e=>{input.value=e.results[0][0].transcript;mic.textContent='🎙';input.focus()};recognition.onerror=recognition.onend=()=>mic.textContent='🎙'}else{mic.title='এই ব্রাউজারে voice input সমর্থিত নয়';mic.addEventListener('click',()=>addMessage('এই ব্রাউজারে ভয়েস ইনপুট সমর্থিত নয়। Chrome-এ চেষ্টা করো।','assistant'))}
