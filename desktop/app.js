import {TaskStore,connection,overdueDays,occurrences} from "./task-store.js";
const $ = selector => document.querySelector(selector);
let pointerEditing=false;
const store = new TaskStore(localStorage, () => render());
const state = {
  get tasks() { return store.tasks; },
  set tasks(value) { store.tasks=value; },
  get pending() { return store.pending; },
  date: startDate(new Date()),
  scale: 30,
  selectedId: null,
  undo: null,
  syncTimer: null
};

const timeline = $("#timeline");
const grid = $("#grid");
const blocks = $("#blocks");
const ghost = $("#ghost");

function startDate(value) { return new Date(value.getFullYear(), value.getMonth(), value.getDate()); }
function dayStart(date = state.date) { return date.getTime(); }
function dayEnd(date = state.date) { const next = new Date(date); next.setDate(next.getDate() + 1); return next.getTime(); }
function pad(value) { return String(value).padStart(2, "0"); }
function timeText(ms) { const d = new Date(ms); return `${pad(d.getHours())}:${pad(d.getMinutes())}`; }
function dateKey(date) { return `${date.getFullYear()}-${pad(date.getMonth()+1)}-${pad(date.getDate())}`; }
function snap(minutes) { return Math.max(0, Math.min(1425, Math.round(minutes / 15) * 15)); }
function hourHeight() { return Number.parseFloat(getComputedStyle(document.documentElement).getPropertyValue("--hour")); }
function minuteAt(clientY) { const rect = timeline.getBoundingClientRect(); return snap((clientY - rect.top) / hourHeight() * 60); }
function activeTasks() { return state.tasks.filter(task => !task.deletedAt && !task.completed); }
function inboxTasks() { return activeTasks().filter(task => !task.startAt || task.endAt <= task.startAt); }
function dayTasks() { const start = dayStart(), end = dayEnd(); return occurrences(activeTasks(),start,end); }
function byId(id) { return state.tasks.find(task => task.taskId === id); }

function saveLocal() { store.save(); }
function touch(task) {
  store.put(task);
  clearTimeout(state.syncTimer);
  state.syncTimer = setTimeout(syncNow, 550);
}

function render() {
  if(pointerEditing)return;
  renderDate();
  renderWeek();
  renderInbox();
  renderGrid();
  renderBlocks();
  renderInspector();
}

function renderDate() {
  const today = dateKey(state.date) === dateKey(new Date());
  $("#dateTitle").textContent = `${state.date.getMonth()+1}月${state.date.getDate()}日 周${"日一二三四五六"[state.date.getDay()]}${today ? " · 今天" : ""}`;
}

function renderWeek() {
  const weekday = state.date.getDay() || 7;
  const monday = new Date(state.date); monday.setDate(monday.getDate() - weekday + 1);
  $("#weekStrip").innerHTML = "";
  for (let i=0;i<7;i++) {
    const day = new Date(monday); day.setDate(day.getDate()+i);
    const button = document.createElement("button");
    button.className = `day ${dateKey(day)===dateKey(state.date)?"active":""}`;
    button.innerHTML = `<span>${"一二三四五六日"[i]}</span><strong>${day.getDate()}</strong>`;
    button.addEventListener("click",()=>{ state.date=startDate(day); render(); });
    $("#weekStrip").append(button);
  }
}

function renderInbox() {
  const items = inboxTasks();
  $("#inboxCount").textContent = items.length;
  $("#inboxList").innerHTML = "";
  for (const task of items) {
    const item = document.createElement("div");
    item.className = "inbox-item";
    item.draggable = true;
    item.innerHTML = `<span class="grip">⋮⋮</span><div><strong>${escapeHtml(task.title)}</strong><small>${escapeHtml(task.tagName || "默认")} · 拖到具体时间</small></div>`;
    item.addEventListener("dragstart", event => {
      event.dataTransfer.effectAllowed = "move";
      event.dataTransfer.setData("text/task-id", task.taskId);
    });
    item.addEventListener("click",()=>{state.selectedId=task.taskId;renderInspector();});
    $("#inboxList").append(item);
  }
}

function renderGrid() {
  grid.innerHTML = "";
  for (let hour=0;hour<=24;hour++) {
    const line = document.createElement("div");
    line.className = "hour-line";
    line.style.top = `${hour * hourHeight()}px`;
    line.innerHTML = `<span>${pad(hour)}:00</span>`;
    grid.append(line);
    if (hour<24) for (let q=1;q<4;q++) {
      const quarter = document.createElement("div");
      quarter.className = "quarter-line";
      quarter.style.top = `${(hour + q/4) * hourHeight()}px`;
      grid.append(quarter);
    }
  }
  if (dateKey(state.date) === dateKey(new Date())) {
    const now = new Date();
    const line = document.createElement("div");
    line.className = "now-line";
    line.style.top = `${(now.getHours()+now.getMinutes()/60)*hourHeight()}px`;
    grid.append(line);
  }
}

function renderBlocks() {
  blocks.innerHTML = "";
  for (const task of dayTasks()) {
    const startMinute = Math.max(0,(task.startAt-dayStart())/60000);
    const endMinute = Math.min(1440,(task.endAt-dayStart())/60000);
    const block = document.createElement("article");
    block.className = "task-block";
    block.dataset.id = task.taskId;
    if(task._segmentIndex!==undefined)block.dataset.segment=task._segmentIndex;
    block.dataset.color = colorName(task);
    const late=overdueDays(task,state.date);
    block.classList.toggle("overdue",late>0);
    block.style.top = `${startMinute/60*hourHeight()+3}px`;
    block.style.height = `${Math.max(42,(endMinute-startMinute)/60*hourHeight()-6)}px`;
    block.innerHTML = `<i class="resize top" data-mode="start"></i><strong>${escapeHtml(task.title)}</strong><small>${late?`逾期${late}天 · `:""}${timeText(task.startAt)} – ${timeText(task.endAt)}</small><i class="resize bottom" data-mode="end"></i>`;
    block.addEventListener("pointerdown", beginPointerEdit);
    block.addEventListener("click", event => { if (!event.defaultPrevented) { state.selectedId=task.taskId; renderInspector(); } });
    blocks.append(block);
  }
}

function beginPointerEdit(event) {
  if (event.button !== 0) return;
  pointerEditing=true;
  const block = event.currentTarget;
  const master = byId(block.dataset.id);
  const segmentIndex=block.dataset.segment===undefined?null:Number(block.dataset.segment);
  const task=segmentIndex===null?master:{...master,startAt:master.segments[segmentIndex].startAt,endAt:Math.max(master.segments[segmentIndex].endAt,master.segments[segmentIndex].startAt+30*60000)};
  const originalMaster=structuredClone(master);
  const mode = event.target.dataset.mode || "move";
  const original = structuredClone(task);
  const startY = event.clientY;
  let changed = false;
  const move = pointer => {
    const delta = Math.round(((pointer.clientY-startY)/hourHeight()*60)/15)*15;
    let start = original.startAt, end = original.endAt;
    if (mode === "move") { start += delta*60000; end += delta*60000; }
    if (mode === "start") start = Math.min(end-15*60000,start+delta*60000);
    if (mode === "end") end = Math.max(start+15*60000,end+delta*60000);
    const min = dayStart(), max = dayEnd();
    if (start<min) { if(mode==="move") end+=min-start; start=min; }
    if (end>max) { if(mode==="move") start-=end-max; end=max; }
    task.startAt=start; task.endAt=end; changed ||= Math.abs(pointer.clientY-startY)>3;
    const startMinute=(start-dayStart())/60000,endMinute=(end-dayStart())/60000;
    block.style.top=`${startMinute/60*hourHeight()+3}px`;
    block.style.height=`${Math.max(42,(endMinute-startMinute)/60*hourHeight()-6)}px`;
    block.querySelector("small").textContent=`${timeText(start)} – ${timeText(end)}`;
  };
  const up = pointer => {
    pointerEditing=false;
    document.removeEventListener("pointermove",move); document.removeEventListener("pointerup",up);document.removeEventListener("pointercancel",up);
    if(pointer.type==="pointercancel"){store.reload();render();return;}
    if (!changed) { store.reload(); render(); return; }
    const collided = hasCollision(task);
    if(segmentIndex!==null){
      master.segments[segmentIndex]={startAt:task.startAt,endAt:task.endAt};
      master.startAt=Math.min(...master.segments.map(s=>s.startAt));master.endAt=Math.max(...master.segments.map(s=>s.endAt));
    }
    touch(master);
    showToast(collided ? "时间已保存 · 当前时段存在重叠" : "时间已调整",()=>touch(originalMaster));
  };
  document.addEventListener("pointermove",move); document.addEventListener("pointerup",up,{once:true});document.addEventListener("pointercancel",up,{once:true});
}

timeline.addEventListener("dragover",event=>{
  if (!event.dataTransfer.types.includes("text/task-id")) return;
  event.preventDefault();
  const minute=minuteAt(event.clientY);
  ghost.hidden=false; ghost.style.top=`${minute/60*hourHeight()+3}px`; ghost.style.height=`${hourHeight()-6}px`; ghost.textContent=`${pad(Math.floor(minute/60))}:${pad(minute%60)} · 松手排程`;
});
timeline.addEventListener("dragleave",event=>{if(!timeline.contains(event.relatedTarget))ghost.hidden=true;});
timeline.addEventListener("drop",event=>{
  event.preventDefault(); ghost.hidden=true;
  const task=byId(event.dataTransfer.getData("text/task-id")); if(!task)return;
  const previous=structuredClone(task),minute=minuteAt(event.clientY);
  task.startAt=dayStart()+minute*60000; task.endAt=task.startAt+60*60000; task.originalScheduledAt ||= task.startAt; task.mode="TIMELINE";
  touch(task); showToast(hasCollision(task)?"已排程 · 注意时间重叠":`已排入 ${timeText(task.startAt)}`,()=>{Object.assign(task,previous);touch(task);});
});

function hasCollision(task) { return dayTasks().some(other=>other.taskId!==task.taskId&&other.startAt<task.endAt&&other.endAt>task.startAt); }

$("#captureForm").addEventListener("submit",event=>{
  event.preventDefault(); const input=$("#captureInput"),title=input.value.trim(); if(!title)return;
  const task={taskId:crypto.randomUUID(),title,notes:"",kind:"TODO",mode:"TODO_BOX",startAt:0,endAt:0,timezone:Intl.DateTimeFormat().resolvedOptions().timeZone,version:0,updatedAt:Date.now(),deletedAt:0,completed:false,tagName:"默认"};
  state.tasks.push(task); input.value=""; touch(task);
});

$("#prevButton").onclick=()=>{state.date.setDate(state.date.getDate()-1);state.date=startDate(state.date);render();};
$("#nextButton").onclick=()=>{state.date.setDate(state.date.getDate()+1);state.date=startDate(state.date);render();};
$("#navToday").onclick=()=>$("#todayButton").click();
$("#todayButton").onclick=()=>{state.date=startDate(new Date());render();};
document.querySelectorAll(".zoom button").forEach(button=>button.onclick=()=>{
  state.scale=Number(button.dataset.scale); document.querySelectorAll(".zoom button").forEach(item=>item.classList.toggle("active",item===button));
  document.documentElement.style.setProperty("--hour",state.scale===15?"92px":state.scale===30?"72px":"54px");render();
});
$(".panel-title").addEventListener("click",()=>$(".inbox-panel").classList.toggle("open"));
$("#syncButton").onclick=syncNow;
$("#widgetButton").onclick=()=>window.misterWind?window.misterWind.openWidget():window.open("/widget.html","mister-wind-widget","width=380,height=640");

function renderInspector() {
  const task=byId(state.selectedId); const form=$("#inspectorForm");
  $("#emptyInspector").hidden=Boolean(task); form.hidden=!task; if(!task)return;
  $("#returnInbox").hidden=task.kind!=="TODO";
  const visible=dayTasks().find(t=>t.taskId===task.taskId)||task;
  $("#taskTitle").value=task.title; $("#taskNotes").value=task.notes||""; $("#taskStart").value=visible.startAt?timeText(visible.startAt):""; $("#taskEnd").value=visible.endAt?timeText(visible.endAt):"";
}
$("#inspectorForm").addEventListener("submit",event=>{
  event.preventDefault();const task=byId(state.selectedId);if(!task)return;
  task.title=$("#taskTitle").value.trim()||task.title;task.notes=$("#taskNotes").value;
  if($("#taskStart").value&&$("#taskEnd").value){const [sh,sm]=$("#taskStart").value.split(":").map(Number),[eh,em]=$("#taskEnd").value.split(":").map(Number);task.startAt=dayStart()+(sh*60+sm)*60000;task.endAt=dayStart()+(eh*60+em)*60000;if(task.endAt<=task.startAt)task.endAt=task.startAt+15*60000;task.mode="TIMELINE";}
  if(task.kind==="SCHEDULE"&&task.segments?.length){
    const segment=dayTasks().find(t=>t.taskId===task.taskId)?._segmentIndex;
    if(segment!==undefined){task.segments[segment]={startAt:task.startAt,endAt:task.endAt};task.startAt=Math.min(...task.segments.map(s=>s.startAt));task.endAt=Math.max(...task.segments.map(s=>s.endAt));}
  }
  touch(task);showToast("任务已保存");
});
$("#returnInbox").onclick=()=>{const task=byId(state.selectedId);if(!task||task.kind!=="TODO")return;const previous=structuredClone(task);task.startAt=0;task.endAt=0;task.originalScheduledAt=0;task.mode="TODO_BOX";touch(task);showToast("任务已返回收集箱",()=>{Object.assign(task,previous);touch(task);});};

async function syncNow() {
  $("#syncState").textContent="正在同步…";
  try {
    const info=await connection();
    if(!await store.sync({key:info.key}))return;
    $("#syncState").textContent=`已同步 · ${new Date().toLocaleTimeString("zh-CN",{hour:"2-digit",minute:"2-digit"})}`;
  } catch(error) { $("#syncState").textContent=error.message.includes("配对")?error.message:"离线 · 改动已保存在本机"; }
}
$("#connectPhone").onclick=async()=>{
  if(window.mwCloud){await window.mwCloud.openPairing();return;}
  const info=await connection();
  if(window.misterWind){
    $("#desktopAddress").value=info.addresses[0]||"请连接 Wi-Fi 后重试";
    $("#desktopPairing").value=info.key;
    $("#connectionDialog").showModal();
  }else{
    const key=prompt("输入电脑应用显示的配对码（独立运行无配对的服务可留空）",info.key);
    if(key!==null){localStorage.setItem("mw.pairingKey",key.trim());syncNow();}
  }
};
$("#completeTask").onclick=()=>{const task=byId(state.selectedId);if(task){touch({...task,completed:!task.completed});syncNow();}};
$("#deleteTask").onclick=()=>{const task=byId(state.selectedId);if(task && confirm(`确定删除「${task.title}」吗？删除会同步到手机。`)){touch({...task,deletedAt:Date.now()});state.selectedId=null;renderInspector();syncNow();}};

function getDeviceId(){let id=localStorage.getItem("mw.device");if(!id){id=crypto.randomUUID();localStorage.setItem("mw.device",id);}return id;}
function showToast(message,undo){const toast=$("#toast");toast.querySelector("span").textContent=message;toast.querySelector("button").hidden=!undo;toast.querySelector("button").onclick=()=>{undo?.();toast.hidden=true;};toast.hidden=false;clearTimeout(state.undo);state.undo=setTimeout(()=>toast.hidden=true,6000);}
function colorName(task){const value=(task.tagName||task.title||"").charCodeAt(0)%4;return ["","pink","blue","yellow"][value];}
function escapeHtml(value){return String(value??"").replace(/[&<>'"]/g,char=>({"&":"&amp;","<":"&lt;",">":"&gt;","'":"&#39;",'"':"&quot;"}[char]));}

store.rollover();
render();
syncNow();
setInterval(()=>{store.rollover();syncNow();},5_000);
if(new URLSearchParams(location.search).has("widget"))document.body.classList.add("widget-mode");
if(!window.misterWind && !window.mwCloud && "serviceWorker" in navigator)navigator.serviceWorker.register("/sw.js").catch(()=>{});
