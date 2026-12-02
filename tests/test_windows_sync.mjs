import test from 'node:test';
import assert from 'node:assert/strict';
import {mkdtemp,writeFile,readFile,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {Readable} from 'node:stream';
import {createSyncServer,mergeTask} from '../sync-server/server.mjs';
import {TaskStore,overdueDays,occurrences} from '../desktop/task-store.js';

function storage(){const map=new Map();return {getItem:key=>map.get(key)||null,setItem:(key,value)=>map.set(key,String(value))};}
const task=(id,patch={})=>({taskId:id,title:id,kind:'TODO',version:1,updatedAt:100,startAt:0,endAt:0,completed:false,deletedAt:0,...patch});
async function request(handler,url,{method='GET',body,chunks,key='test-key'}={}){
  const req=Readable.from(chunks||(body===undefined?[]:[typeof body==='string'?body:JSON.stringify(body)]));req.url=url;req.method=method;req.headers={'x-mw-key':key};
  let status,headers,result;
  const res={writeHead(code,h){status=code;headers=h;return this;},end(data){result=data;return this;}};
  await handler(req,res);return {status,headers,text:result?.toString(),json:()=>JSON.parse(result)};
}
async function fixture(fn){const root=await mkdtemp(join(tmpdir(),'mw-sync-'));const server=await createSyncServer({dataFile:join(root,'tasks.json'),pairingKey:'test-key'});try{await fn(server,root);}finally{await server.drain();await rm(root,{recursive:true,force:true});}}

test('pairing, simultaneous sync requests, deletion tombstones and restart persistence',async()=>fixture(async(server,root)=>{
  assert.equal((await request(server.handler,'/api/health',{key:'wrong'})).status,401);
  const responses=await Promise.all(['android','widget'].map(id=>request(server.handler,'/api/sync',{method:'POST',body:{changes:[{task:task(id)}]}})));
  assert.ok(responses.every(r=>r.status===200));
  assert.equal((await request(server.handler,'/api/tasks')).json().tasks.length,2);
  await request(server.handler,'/api/sync',{method:'POST',body:{changes:[{operation:'DELETE',task:task('android',{version:2,deletedAt:300,updatedAt:300})}]}});
  await request(server.handler,'/api/sync',{method:'POST',body:{changes:[{task:task('android')}]}});
  const restarted=await createSyncServer({dataFile:join(root,'tasks.json'),pairingKey:'test-key'});
  assert.equal((await request(restarted.handler,'/api/tasks')).json().tasks.find(t=>t.taskId==='android').deletedAt,300);
}));

test('invalid requests, traversal and corrupt storage do not overwrite data',async()=>fixture(async(server,root)=>{
  assert.equal((await request(server.handler,'/api/sync',{method:'POST',body:'{' })).status,400);
  assert.equal((await request(server.handler,'/api/sync',{method:'POST',body:{changes:{}}})).status,400);
  assert.equal((await request(server.handler,'/%2e%2e%2fREADME.md')).status,403);
  await writeFile(join(root,'tasks.json'),'not json');
  assert.equal((await request(server.handler,'/api/sync',{method:'POST',body:{changes:[]}})).status,500);
  assert.equal(await readFile(join(root,'tasks.json'),'utf8'),'not json');
}));

test('an edit during in-flight sync stays pending and is not overwritten',async()=>{
  const data=storage();const store=new TaskStore(data);store.put(task('todo'));
  let release;const response=new Promise(resolve=>release=resolve);
  const syncing=store.sync({fetcher:()=>response});const sent=structuredClone(store.tasks[0]);
  store.put({...store.tasks[0],title:'edited while uploading'});
  release({ok:true,json:async()=>({tasks:[sent]})});await syncing;
  assert.equal(store.pending.size,1);assert.equal(store.tasks[0].title,'edited while uploading');
  await store.sync({fetcher:async()=>({ok:true,json:async()=>({tasks:[...store.pending.values()]})})});
  assert.equal(store.pending.size,0);
});

test('main and widget windows share data; failed network leaves edits on disk',async()=>{
  const data=storage(),main=new TaskStore(data),widget=new TaskStore(data);
  main.put(task('todo'));widget.put({...main.tasks[0],completed:true});main.reload();
  assert.equal(main.tasks[0].completed,true);
  await assert.rejects(main.sync({fetcher:async()=>{throw Error('offline');}}));
  const restarted=new TaskStore(data);assert.equal(restarted.pending.size,1);assert.equal(restarted.tasks[0].completed,true);
});

test('rollover retains original due date, duration and excludes completed/scheduled records',()=>{
  const data=storage(),store=new TaskStore(data),old=new Date(2026,9,9,9,30).getTime(),today=new Date(2026,9,11);
  store.put(task('late',{startAt:old,endAt:old+3600000}));store.put(task('done',{startAt:old,endAt:old+3600000,completed:true}));
  store.put(task('schedule',{startAt:old,endAt:old+3600000,kind:'SCHEDULE'}));store.rollover(today);
  const moved=store.tasks.find(t=>t.taskId==='late');assert.equal(overdueDays(moved,today),2);assert.equal(moved.endAt-moved.startAt,3600000);
  assert.equal(new Date(moved.startAt).getHours(),9);assert.equal(store.rollover(today),false);
  assert.equal(store.tasks.find(t=>t.taskId==='done').startAt,old);
  assert.equal(store.tasks.find(t=>t.taskId==='schedule').startAt,old);
});

test('multi-segment routines do not become a continuous multi-day block',()=>{
  const days=[Date.UTC(2026,9,9,9),Date.UTC(2026,9,11,9)];
  const routine=task('routine',{kind:'SCHEDULE',startAt:days[0],endAt:days[1]+3600000,segments:days.map(startAt=>({startAt,endAt:startAt+3600000}))});
  assert.equal(occurrences([routine],Date.UTC(2026,9,10),Date.UTC(2026,9,11)).length,0);
  const blocks=occurrences([routine],Date.UTC(2026,9,11),Date.UTC(2026,9,12));assert.equal(blocks.length,1);assert.equal(blocks[0]._segmentIndex,1);
});

test('sync preserves original deadline across old clients and explicit return to inbox',()=>{
  const map=new Map();mergeTask(map,task('todo',{startAt:100,originalScheduledAt:50}));mergeTask(map,task('todo',{version:2,startAt:300}));
  assert.equal(map.get('todo').originalScheduledAt,50);mergeTask(map,task('todo',{version:3,originalScheduledAt:0}));assert.equal(map.get('todo').originalScheduledAt,0);
});

// TCP may split Chinese characters between byte chunks.
test('Chinese titles survive UTF-8 split across network chunks',async()=>fixture(async(server)=>{
  const bytes=Buffer.from(JSON.stringify({changes:[{task:task('unicode',{title:'桌面待办：阅读📚'})}]}));
  const chunks=[...bytes].map(byte=>Buffer.from([byte]));
  const response=await request(server.handler,'/api/sync',{method:'POST',chunks});
  assert.equal(response.status,200);assert.equal(response.json().tasks[0].title,'桌面待办：阅读📚');
}));

test('actual focus range survives sync and edits by clients without log fields',()=>{
  const map=new Map();mergeTask(map,task('focus',{focusStartAt:1000,focusEndAt:61000,focusDurationMs:60000}));
  mergeTask(map,task('focus',{version:2,title:'renamed by older client'}));
  assert.equal(map.get('focus').focusStartAt,1000);assert.equal(map.get('focus').focusEndAt,61000);assert.equal(map.get('focus').focusDurationMs,60000);
});
