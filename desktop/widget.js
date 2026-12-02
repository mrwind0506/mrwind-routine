import {TaskStore,connection,dayStart,overdueDays,occurrences} from './task-store.js';
const $=selector=>document.querySelector(selector);
const store=new TaskStore(localStorage,render);
let date=new Date(),month=new Date(date.getFullYear(),date.getMonth(),1),mode='agenda',deleteId=null,lastToday=dayStart(),messageTimer;
const pad=n=>String(n).padStart(2,'0');
const time=ms=>{const d=new Date(ms);return `${pad(d.getHours())}:${pad(d.getMinutes())}`;};
const sameDay=(a,b)=>dayStart(new Date(a))===dayStart(new Date(b));
function tasksOn(day){const start=dayStart(day),end=new Date(day.getFullYear(),day.getMonth(),day.getDate()+1).getTime();return occurrences(store.tasks,start,end).sort((a,b)=>Number(a.completed)-Number(b.completed)||a.startAt-b.startAt);}
function notify(text){$('#message').textContent=text;$('#message').hidden=false;clearTimeout(messageTimer);messageTimer=setTimeout(()=>$('#message').hidden=true,3500);}
function taskList(target,tasks){
  target.replaceChildren();
  if(!tasks.length){const empty=document.createElement('div');empty.className='empty';const title=document.createElement('strong');title.textContent='给今天留一点余地';empty.append(title,'暂无任务，可以在下方新增待办。');target.append(empty);return;}
  for(const task of tasks){
    const late=overdueDays(task,date),row=document.createElement('article');row.className=`task ${task.completed?'done':''} ${late?'overdue':''}`;
    const check=document.createElement('button');check.className='complete';check.textContent=task.completed?'✓':'';check.setAttribute('aria-label',`${task.completed?'恢复':'完成'} ${task.title}`);
    check.onclick=()=>{store.put({...store.tasks.find(t=>t.taskId===task.taskId),completed:!task.completed});sync();};
    const copy=document.createElement('div');copy.className='task-copy';
    const title=document.createElement('strong');title.textContent=task.title;
    const timing=document.createElement('p');timing.className='task-time';timing.textContent=(late?`逾期${late}天 · `:'')+(task.startAt?`${time(task.startAt)} – ${time(task.endAt)}`:'未定时间');
    const tag=document.createElement('p');tag.textContent=task.tagName||'默认';copy.append(title,timing,tag);
    const remove=document.createElement('button');remove.className='delete';remove.textContent='×';remove.setAttribute('aria-label',`删除 ${task.title}`);
    remove.onclick=()=>{deleteId=task.taskId;$('#deleteTitle').textContent=task.title;$('#deleteDialog').showModal();};
    row.append(check,copy,remove);target.append(row);
  }
}
function render(){
  $('#todayLabel').textContent=new Date().toLocaleDateString('zh-CN',{month:'long',day:'numeric',weekday:'short'});
  $('#dayTitle').textContent=date.toLocaleDateString('zh-CN',{month:'long',day:'numeric',weekday:'short'});
  const tasks=tasksOn(date),done=tasks.filter(t=>t.completed).length;
  $('#daySummary').textContent=`${tasks.length} 项安排 · ${done} 项已完成`;
  taskList($('#agendaList'),tasks);taskList($('#monthTasks'),tasks);
  $('#selectedDateLabel').textContent=date.toLocaleDateString('zh-CN',{month:'long',day:'numeric'})+'的安排';
  $('#monthTitle').textContent=month.toLocaleDateString('zh-CN',{year:'numeric',month:'long'});
  const grid=$('#monthGrid');grid.replaceChildren();const first=new Date(month);first.setDate(1-((first.getDay()+6)%7));
  for(let i=0;i<42;i++){
    const day=new Date(first);day.setDate(first.getDate()+i);const cell=document.createElement('button');cell.textContent=day.getDate();
    cell.className=[day.getMonth()!==month.getMonth()?'outside':'',sameDay(day,new Date())?'today':'',sameDay(day,date)?'selected':''].join(' ');
    cell.setAttribute('aria-label',day.toLocaleDateString('zh-CN'));cell.setAttribute('aria-pressed',String(sameDay(day,date)));
    if(tasksOn(day).length)cell.append(document.createElement('i'));
    cell.onclick=()=>{date=day;render();};grid.append(cell);
  }
  const inbox=store.tasks.filter(t=>!t.deletedAt&&!t.completed&&(!t.startAt||t.endAt<=t.startAt));
  $('#inboxCount').textContent=inbox.length+' 项';taskList($('#todoList'),inbox);
  for(const name of ['agenda','month','todos']){document.querySelector(`[data-mode=${name}]`).classList.toggle('active',mode===name);$('#'+name+'View').hidden=mode!==name;}
}
async function sync(){
  $('#syncState').textContent='正在同步…';
  try{const info=await connection();if(!await store.sync({key:info.key}))return;$('#syncState').textContent=`已同步 ${new Date().toLocaleTimeString('zh-CN',{hour:'2-digit',minute:'2-digit'})}`;}
  catch(error){$('#syncState').textContent=error.message.includes('配对')?error.message:'离线 · 已保存到本机';}
}
async function saveSettings(patch){
  try{if(!window.misterWind)throw new Error('请在 Windows 应用内使用此设置');const settings=await window.misterWind.updateSettings(patch);document.body.classList.toggle('locked',settings.locked);$('#settingError').textContent='';}
  catch(error){$('#settingError').textContent=error.message;}
}
for(const button of document.querySelectorAll('[data-mode]'))button.onclick=()=>{mode=button.dataset.mode;render();if(window.misterWind)saveSettings({widgetMode:mode});};
$('#previousDay').onclick=()=>{date.setDate(date.getDate()-1);render();};$('#nextDay').onclick=()=>{date.setDate(date.getDate()+1);render();};
$('#previousMonth').onclick=()=>{month.setMonth(month.getMonth()-1);render();};$('#nextMonth').onclick=()=>{month.setMonth(month.getMonth()+1);render();};
$('#backToday').onclick=()=>{date=new Date();month=new Date(date.getFullYear(),date.getMonth(),1);render();};
$('#quickCapture').onsubmit=event=>{event.preventDefault();const title=$('#quickInput').value.trim();if(!title)return;
  store.put({taskId:crypto.randomUUID(),title,notes:'',kind:'TODO',mode:'TODO_BOX',startAt:0,endAt:0,originalScheduledAt:0,completed:false,deletedAt:0,tagName:'默认',version:0});$('#quickInput').value='';sync();};
$('#cancelDelete').onclick=()=>$('#deleteDialog').close();$('#confirmDelete').onclick=()=>{const task=store.tasks.find(t=>t.taskId===deleteId);if(task)store.put({...task,deletedAt:Date.now()});$('#deleteDialog').close();sync();};
$('#syncButton').onclick=sync;
$('#mainButton').onclick=()=>window.misterWind?window.misterWind.openMain():window.open('/','mister-wind-main');
$('#hideButton').onclick=()=>window.misterWind?window.misterWind.closeWidget():window.close();
$('#settingsButton').onclick=async()=>{
  if(window.misterWind){const settings=await window.misterWind.settings();$('#topmost').checked=settings.alwaysOnTop;$('#lockPosition').checked=settings.locked;$('#startOnLogin').checked=settings.startOnLogin;$('#desktopMode').value=settings.desktopMode;}
  $('#settingsDialog').showModal();
};
$('#topmost').onchange=()=>saveSettings({alwaysOnTop:$('#topmost').checked});$('#lockPosition').onchange=()=>saveSettings({locked:$('#lockPosition').checked});$('#startOnLogin').onchange=()=>saveSettings({startOnLogin:$('#startOnLogin').checked});
$('#desktopMode').onchange=async()=>{try{if(!window.misterWind)throw new Error('请在 Windows 应用中使用');await window.misterWind.desktopMode($('#desktopMode').value);$('#settingError').textContent='';}catch(error){$('#settingError').textContent=error.message;}};
$('#connectionButton').onclick=async()=>{const info=await connection();$('#connectionAddress').value=info.addresses[0]||'未检测到局域网，请检查 Wi-Fi';$('#pairingKey').value=info.key;$('#connectionDialog').showModal();};
$('#copyConnection').onclick=async()=>{try{await navigator.clipboard.writeText(`电脑地址：${$('#connectionAddress').value}\n配对码：${$('#pairingKey').value}`);notify('连接信息已复制');}catch{notify('请选中地址和配对码手动复制');}};
if(window.misterWind){const settings=await window.misterWind.settings();mode=settings.widgetMode;document.body.classList.toggle('locked',settings.locked);}
store.rollover();render();sync();
setInterval(()=>{const today=dayStart();if(today!==lastToday){if(dayStart(date)===lastToday)date=new Date();lastToday=today;}store.rollover();sync();},5000);
