export function dayStart(date=new Date()){return new Date(date.getFullYear(),date.getMonth(),date.getDate()).getTime();}
export function overdueDays(task,date=new Date()){
  if(task.kind!=='TODO' || task.completed || !task.originalScheduledAt)return 0;
  const a=new Date(task.originalScheduledAt);
  return Math.max(0,Math.round((Date.UTC(date.getFullYear(),date.getMonth(),date.getDate())-Date.UTC(a.getFullYear(),a.getMonth(),a.getDate()))/86400000));
}
function read(storage,key){try{const data=JSON.parse(storage.getItem(key)||'[]');return Array.isArray(data)?data:[];}catch{return [];}}
export class TaskStore{
  constructor(storage=globalThis.localStorage,onChange=()=>{},prefix=globalThis.mwCloud?.storagePrefix||'mw.'){
    this.prefix=prefix;
    this.storage=storage;this.onChange=onChange;this.syncing=false;this.reload();
    globalThis.addEventListener?.('storage',event=>{if([this.prefix+'tasks',this.prefix+'pending'].includes(event.key)){this.reload();this.onChange();}});
  }
  reload(){this.tasks=read(this.storage,this.prefix+'tasks');this.pending=new Map(read(this.storage,this.prefix+'pending').map(t=>[t.taskId,t]));}
  save(){this.storage.setItem(this.prefix+'tasks',JSON.stringify(this.tasks));this.storage.setItem(this.prefix+'pending',JSON.stringify([...this.pending.values()]));}
  put(task){
    this.reload();
    const current=this.tasks.find(t=>t.taskId===task.taskId);
    const next={...task,version:Math.max(Number(task.version||0),Number(current?.version||0))+1,
      updatedAt:Math.max(Date.now(),Number(current?.updatedAt||0)+1),timezone:Intl.DateTimeFormat().resolvedOptions().timeZone};
    Object.assign(task,next);
    if(current)Object.assign(current,next);else this.tasks.push(next);
    this.pending.set(next.taskId,structuredClone(next));this.save();this.onChange();return next;
  }
  rollover(today=new Date()){
    this.reload();let changed=false;
    for(const task of this.tasks){
      if(task.kind!=='TODO'||task.completed||task.deletedAt||!task.startAt||task.endAt<=task.startAt||task.startAt>=dayStart(today))continue;
      const original=task.startAt, duration=task.endAt-task.startAt, date=new Date(original);
      date.setFullYear(today.getFullYear(),today.getMonth(),today.getDate());
      task.originalScheduledAt ||= original;task.startAt=date.getTime();task.endAt=task.startAt+duration;
      task.version=Number(task.version||0)+1;task.updatedAt=Date.now();
      this.pending.set(task.taskId,structuredClone(task));changed=true;
    }
    if(changed){this.save();this.onChange();}return changed;
  }
  async sync({fetcher=globalThis.fetch,key=''}={}){
    if(this.syncing)return false;
    this.syncing=true;this.reload();
    const sent=new Map([...this.pending].map(([id,t])=>[id,structuredClone(t)]));
    try{
      const response=await fetcher('/api/sync',{method:'POST',headers:{'Content-Type':'application/json',...(key?{'X-MW-Key':key}:{})},
        body:JSON.stringify({changes:[...sent.values()].map(task=>({operation:task.deletedAt?'DELETE':'UPSERT',task}))})});
      if(!response.ok)throw new Error(response.status===401?'请填写同步配对密钥':`同步服务错误 ${response.status}`);
      const data=await response.json();if(!Array.isArray(data.tasks))throw new Error('同步数据格式错误');
      this.reload();
      const before=JSON.stringify(this.tasks);
      for(const [id,snapshot]of sent){
        const pending=this.pending.get(id);
        const remote=data.tasks.find(t=>t.taskId===id);
        if(pending && pending.version===snapshot.version && pending.updatedAt===snapshot.updatedAt
          &&remote&&(remote.version>snapshot.version||(remote.version===snapshot.version&&remote.updatedAt>=snapshot.updatedAt)))this.pending.delete(id);
      }
      const map=new Map(this.tasks.map(t=>[t.taskId,t]));
      for(const remote of data.tasks){
        const local=map.get(remote.taskId);
        if(this.pending.has(remote.taskId))continue;
        if(!local||remote.version>local.version||(remote.version===local.version&&remote.updatedAt>=local.updatedAt))map.set(remote.taskId,remote);
      }
      this.tasks=[...map.values()];this.save();if(JSON.stringify(this.tasks)!==before)this.onChange();return true;
    }finally{this.syncing=false;}
  }
}
export async function connection(){
  if(globalThis.mwCloud)return {key:globalThis.mwCloud.authKey||'',addresses:[location.origin]};
  if(globalThis.misterWind)return globalThis.misterWind.connection();
  return {key:globalThis.localStorage.getItem('mw.pairingKey')||'',addresses:[]};
}

export function occurrences(tasks,start,end){
  return tasks.flatMap(task=>{
    if(task.deletedAt)return [];
    if(task.kind==='SCHEDULE'&&Array.isArray(task.segments)&&task.segments.length){
      return task.segments.flatMap((segment,index)=>{
        const visualEnd=Math.max(segment.startAt+30*60000,segment.endAt);
        return segment.startAt<end&&visualEnd>start?[{...task,startAt:segment.startAt,endAt:visualEnd,_segmentIndex:index}]:[];
      });
    }
    return task.startAt<end&&task.endAt>start?[task]:[];
  });
}
