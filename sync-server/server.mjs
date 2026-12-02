import http from 'node:http';
import { readFile, writeFile, mkdir, rename } from 'node:fs/promises';
import { dirname, extname, join, resolve, relative } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { timingSafeEqual } from 'node:crypto';
import os from 'node:os';

const here = dirname(fileURLToPath(import.meta.url));
export function mergeTask(map, incoming) {
  if (!incoming || typeof incoming.taskId !== 'string' || !incoming.taskId) return;
  const current = map.get(incoming.taskId);
  const version = Number(incoming.version || 1), updatedAt = Number(incoming.updatedAt || 0);
  if (![version, updatedAt, Number(incoming.startAt || 0), Number(incoming.endAt || 0)].every(Number.isFinite)) return;
  if (current && (version < Number(current.version) || (version === Number(current.version) && updatedAt < Number(current.updatedAt)))) return;
  map.set(incoming.taskId, {
    taskId: incoming.taskId, title: String(incoming.title || '未命名任务'), notes: String(incoming.notes || ''),
    kind: incoming.kind === 'SCHEDULE' ? 'SCHEDULE' : 'TODO', mode: String(incoming.mode || 'TODO_BOX'),
    startAt: Number(incoming.startAt || 0), endAt: Number(incoming.endAt || 0),
    originalScheduledAt: Number(incoming.originalScheduledAt ?? current?.originalScheduledAt ?? incoming.startAt ?? 0),
    focusStartAt: Number(incoming.focusStartAt ?? current?.focusStartAt ?? 0),
    focusEndAt: Number(incoming.focusEndAt ?? current?.focusEndAt ?? 0),
    focusDurationMs: Number(incoming.focusDurationMs ?? current?.focusDurationMs ?? 0),
    timezone: String(incoming.timezone || 'Asia/Shanghai'), version, updatedAt: updatedAt || Date.now(),
    deletedAt: Number(incoming.deletedAt || 0), completed: Boolean(incoming.completed),
    tagId: Number(incoming.tagId || 0), tagName: String(incoming.tagName || '默认'),
    tagColor: String(incoming.tagColor || '#5D9874'),
    segments: Array.isArray(incoming.segments) ? incoming.segments.filter(s => Number.isFinite(s.startAt) && Number.isFinite(s.endAt)) : current?.segments || []
  });
}

export function lanAddresses(port) {
  return [...new Set(Object.values(os.networkInterfaces()).flat().filter(a => a && a.family === 'IPv4' && !a.internal)
    .map(a => `http://${a.address}:${port}`))];
}

export async function createSyncServer(options = {}) {
  const desktopRoot = resolve(options.desktopRoot || join(here, '..', 'desktop'));
  const dataFile = options.dataFile || join(here, 'data', 'tasks.json');
  const pairingKey = options.pairingKey || '';
  await mkdir(dirname(dataFile), {recursive: true});
  let writeQueue = Promise.resolve();
  async function loadTasks() {
    try {
      const tasks = JSON.parse(await readFile(dataFile, 'utf8'));
      if (!Array.isArray(tasks)) throw new Error('同步数据格式错误');
      return tasks;
    } catch (error) { if (error.code === 'ENOENT') return []; throw error; }
  }
  async function mergeAndSave(changes) {
    const pending = writeQueue.then(async () => {
      const map = new Map((await loadTasks()).map(t => [t.taskId, t]));
      for (const change of changes) mergeTask(map, change.task);
      const tasks = [...map.values()].sort((a,b) => b.updatedAt - a.updatedAt);
      await writeFile(dataFile + '.tmp', JSON.stringify(tasks, null, 2) + '\n', 'utf8');
      await rename(dataFile + '.tmp', dataFile);
      return tasks;
    });
    writeQueue = pending.catch(() => {});
    return pending;
  }
  function json(res, status, body) {
    res.writeHead(status, {'Content-Type':'application/json; charset=utf-8', 'Cache-Control':'no-store'});
    res.end(JSON.stringify(body));
  }
  function authorized(req) {
    if (!pairingKey) return true;
    const key = Buffer.from(String(req.headers['x-mw-key'] || ''));
    const expected = Buffer.from(pairingKey);
    return key.length === expected.length && timingSafeEqual(key, expected);
  }
  const handler = async (req, res) => {
    try {
      const url = new URL(req.url || '/', 'http://localhost');
      if (req.method === 'OPTIONS') { res.writeHead(204).end(); return; }
      if (url.pathname.startsWith('/api/')) {
        if (!authorized(req)) return json(res,401,{error:'配对码不正确，请重新连接电脑'});
        if (url.pathname === '/api/health' && req.method === 'GET') return json(res,200,{ok:true,now:Date.now()});
        if (url.pathname === '/api/tasks' && req.method === 'GET') { await writeQueue; return json(res,200,{tasks:await loadTasks()}); }
        if (url.pathname === '/api/sync' && req.method === 'POST') {
          const chunks=[];let bytes=0;
          for await (const chunk of req) { const buffer=Buffer.isBuffer(chunk)?chunk:Buffer.from(chunk);bytes+=buffer.length; if(bytes>2_000_000) return json(res,413,{error:'请求过大'});chunks.push(buffer); }
          const raw=Buffer.concat(chunks).toString('utf8');
          let body;
          try { body = JSON.parse(raw || '{}'); } catch { return json(res,400,{error:'JSON 格式错误'}); }
          if (body.changes != null && !Array.isArray(body.changes)) return json(res,400,{error:'changes 必须是数组'});
          return json(res,200,{tasks:await mergeAndSave(body.changes || []),serverTime:Date.now()});
        }
        return json(res,404,{error:'接口不存在'});
      }
      if (req.method !== 'GET' && req.method !== 'HEAD') return json(res,405,{error:'不支持此方法'});
      let pathname;
      try { pathname=decodeURIComponent(url.pathname); } catch { return json(res,400,{error:'地址无效'}); }
      const file=resolve(desktopRoot,pathname==='/'?'index.html':'.'+pathname);
      const path=relative(desktopRoot,file);
      if (path.startsWith('..') || path.includes('\0')) return json(res,403,{error:'不可访问此路径'});
      const content=await readFile(file);
      const types={'.html':'text/html','.css':'text/css','.js':'text/javascript','.json':'application/json','.webmanifest':'application/manifest+json','.png':'image/png'};
      res.writeHead(200, {'Content-Type':types[extname(file)] || 'application/octet-stream', 'Cache-Control':'no-cache',
        'Content-Security-Policy':"default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self'; object-src 'none'; frame-ancestors 'none'"});
      res.end(req.method==='HEAD'?undefined:content);
    } catch (error) { json(res,error.code==='ENOENT'?404:500,{error:error.code==='ENOENT'?'文件不存在':'同步失败，原数据已保留'}); }
  };
  const server=http.createServer(handler);
  return {server,handler,dataFile,drain:()=>writeQueue};
}

if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  const port=Number(process.env.PORT || 8787);
  const {server}=await createSyncServer({dataFile:process.env.MW_DATA_FILE,pairingKey:process.env.MW_PAIRING_KEY});
  server.listen(port,'0.0.0.0',()=> {
    console.log(`Mister Wind desktop: http://localhost:${port}`);
    for(const address of lanAddresses(port)) console.log(`Android sync address: ${address}`);
  });
  server.on('error',error=>{console.error(error.message);process.exitCode=1;});
}
