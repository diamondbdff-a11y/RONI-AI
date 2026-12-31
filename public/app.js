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
  content.append(name,p); el.append(icon,content); messages.append(el); messages.scrollTop=messages.scrollHeight;
  return el;
}
form.addEventListener('submit', async e => {
  e.preventDefault(); const message=input.value.trim(); if(!message)return;
  addMessage(message,'user'); input.value='';
  const wait=addMessage('লিখছে…','assistant');
  try {
    const r=await fetch('/api/chat',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({message})});
    const data=await r.json(); wait.remove(); addMessage(data.reply || 'উত্তর পাওয়া যায়নি।','assistant');
  } catch { wait.remove(); addMessage('সার্ভারের সঙ্গে সংযোগ করা যাচ্ছে না। পরে আবার চেষ্টা করো।','assistant'); }
});
document.getElementById('clear').addEventListener('click',()=>{messages.innerHTML='';addMessage('নতুন কথোপকথন শুরু হয়েছে। কী করতে চাও?','assistant')});
document.getElementById('newChat').addEventListener('click',()=>document.getElementById('clear').click());
fetch('/api/health').then(r=>r.json()).then(d=>{document.getElementById('status').textContent=d.ok?'Connected':'Offline'}).catch(()=>{document.getElementById('status').textContent='Offline'});
const mic=document.getElementById('mic');
const SpeechRecognition=window.SpeechRecognition||window.webkitSpeechRecognition;
if(SpeechRecognition){const recognition=new SpeechRecognition();recognition.lang='bn-BD';recognition.interimResults=false;mic.addEventListener('click',()=>{recognition.start();mic.textContent='⏺'});recognition.onresult=e=>{input.value=e.results[0][0].transcript;mic.textContent='🎙';input.focus()};recognition.onerror=recognition.onend=()=>mic.textContent='🎙'}else{mic.title='এই ব্রাউজারে voice input সমর্থিত নয়';mic.addEventListener('click',()=>addMessage('এই ব্রাউজারে ভয়েস ইনপুট সমর্থিত নয়। Chrome-এ চেষ্টা করো।','assistant'))}
