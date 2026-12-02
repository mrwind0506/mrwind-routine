const {app,BrowserWindow,Tray,Menu,nativeImage,ipcMain,dialog,screen}=require('electron');
const {readFileSync,writeFileSync,mkdirSync,renameSync}=require('node:fs');
const path=require('node:path');
const {pathToFileURL}=require('node:url');
const {randomBytes}=require('node:crypto');
const {execFile}=require('node:child_process');
const userDataRoot=path.join(app.getPath('appData'),'MisterWind');
mkdirSync(userDataRoot,{recursive:true});
app.setPath('userData',userDataRoot);

let mainWindow,widgetWindow,tray,backend,config,origin,quitting=false,desktopAttached=false;
const defaults={widgetMode:'agenda',alwaysOnTop:false,locked:false,startOnLogin:false,desktopMode:'floating',widgetVisible:true};
const resourceRoot=()=>app.isPackaged?process.resourcesPath:path.resolve(__dirname,'..');
const configFile=()=>path.join(app.getPath('userData'),'settings.json');
function loadConfig(){
  try {config={...defaults,...JSON.parse(readFileSync(configFile(),'utf8'))};}
  catch {config={...defaults};}
  if(!config.pairingKey) config.pairingKey=randomBytes(12).toString('hex');
  saveConfig();
}
function saveConfig(){
  mkdirSync(app.getPath('userData'),{recursive:true});
  const file=configFile(); writeFileSync(file+'.tmp',JSON.stringify(config,null,2)); renameSync(file+'.tmp',file);
}
function safeBounds(saved,fallback){
  const b={...fallback,...saved};
  const valid=screen.getAllDisplays().some(d=>b.x+80>d.workArea.x && b.x<d.workArea.x+d.workArea.width-80 && b.y+60>d.workArea.y && b.y<d.workArea.y+d.workArea.height-60);
  return valid?b:fallback;
}
function protect(win){
  win.webContents.setWindowOpenHandler(()=>({action:'deny'}));
  win.webContents.on('will-navigate',(event,url)=>{if(new URL(url).origin!==origin)event.preventDefault();});
  win.webContents.session.setPermissionRequestHandler((_webContents,_permission,callback)=>callback(false));
}
function createMain(){
  if(mainWindow && !mainWindow.isDestroyed()){mainWindow.show();mainWindow.focus();return;}
  mainWindow=new BrowserWindow({width:1380,height:900,minWidth:1100,minHeight:700,title:'米斯特温德',backgroundColor:'#F2F4FB',
    icon:path.join(__dirname,'assets/icon.png'),webPreferences:{preload:path.join(__dirname,'preload.cjs'),sandbox:true,contextIsolation:true,nodeIntegration:false}});
  protect(mainWindow); mainWindow.loadURL(origin+'/');
  mainWindow.on('close',e=>{if(!quitting){e.preventDefault();mainWindow.hide();}});
}
async function setDesktopMode(mode){
  if(!['desktop','floating'].includes(mode)) throw new Error('未知模式');
  if(!widgetWindow || widgetWindow.isDestroyed())createWidget();
  if(process.platform!=='win32' && mode==='desktop')throw new Error('桌面嵌入仅支持 Windows');
  if(process.platform==='win32'){
    const handle=widgetWindow.getNativeWindowHandle();
    const hwnd=(handle.length===8?handle.readBigUInt64LE():BigInt(handle.readUInt32LE())).toString();
    await new Promise((resolve,reject)=>execFile('powershell.exe',['-NoProfile','-NonInteractive','-ExecutionPolicy','Bypass','-File',path.join(app.isPackaged?process.resourcesPath:__dirname,'native/desktop.ps1'),'-Handle',hwnd,'-Mode',mode],
      {windowsHide:true,timeout:12000},(error,stdout,stderr)=>error?reject(new Error(stderr||error.message)):stdout.includes('OK')?resolve():reject(new Error('未能找到桌面宿主'))));
  }
  desktopAttached=mode==='desktop'; config.desktopMode=mode;saveConfig();
  widgetWindow.setAlwaysOnTop(!desktopAttached && config.alwaysOnTop);
  return {mode,attached:desktopAttached};
}
function createWidget(){
  if(widgetWindow && !widgetWindow.isDestroyed()){widgetWindow.show();return;}
  const area=screen.getPrimaryDisplay().workArea;
  const bounds=safeBounds(config.widgetBounds,{x:area.x+area.width-392,y:area.y+40,width:360,height:590});
  widgetWindow=new BrowserWindow({...bounds,minWidth:320,minHeight:380,frame:false,skipTaskbar:true,resizable:!config.locked,
    movable:!config.locked,alwaysOnTop:config.alwaysOnTop,backgroundColor:'#FFFDF8',show:false,
    webPreferences:{preload:path.join(__dirname,'preload.cjs'),sandbox:true,contextIsolation:true,nodeIntegration:false}});
  protect(widgetWindow);widgetWindow.loadURL(origin+'/widget.html');
  widgetWindow.once('ready-to-show',async()=>{
    widgetWindow.show();
    if(config.desktopMode==='desktop')try{await setDesktopMode('desktop');}catch(error){desktopAttached=false;config.desktopMode='floating';saveConfig();dialog.showErrorBox('桌面固定未生效，已使用浮动小组件',error.message);}
  });
  let saveTimer;
  const remember=()=>{clearTimeout(saveTimer);saveTimer=setTimeout(()=>{if(widgetWindow&&!widgetWindow.isDestroyed()){config.widgetBounds=widgetWindow.getBounds();saveConfig();}},300);};
  widgetWindow.on('move',remember);widgetWindow.on('resize',remember);
  widgetWindow.on('close',event=>{if(!quitting){event.preventDefault();widgetWindow.hide();config.widgetVisible=false;saveConfig();}});
  widgetWindow.on('closed',()=>{clearTimeout(saveTimer);widgetWindow=null;desktopAttached=false;});
}
function trayMenu(){
  tray.setContextMenu(Menu.buildFromTemplate([
    {label:'打开米斯特温德',click:createMain},
    {label:'显示桌面小组件',click:()=>{config.widgetVisible=true;saveConfig();createWidget();}},
    {label:'隐藏小组件',click:()=>{widgetWindow?.hide();config.widgetVisible=false;saveConfig();}},
    {type:'separator'},
    {label:'退出（手机同步服务也将停止）',click:()=>{quitting=true;app.quit();}}
  ]));
}
function trusted(event){
  const sender=[mainWindow,widgetWindow].find(w=>w&&!w.isDestroyed()&&w.webContents===event.sender);
  if(!sender || !event.senderFrame || new URL(event.senderFrame.url).origin!==origin)throw new Error('来源不受信任');
  return sender;
}
function handlers(lanAddresses){
  const handle=(channel,fn)=>ipcMain.handle(channel,(event,...args)=>{trusted(event);return fn(...args);});
  handle('mw:connection',()=>({origin,key:config.pairingKey,addresses:lanAddresses(8787),port:8787}));
  handle('mw:widget',()=>{config.widgetVisible=true;saveConfig();createWidget();});
  handle('mw:main',createMain);
  handle('mw:settings',()=>({...config,pairingKey:undefined,desktopAttached}));
  handle('mw:update-settings',patch=>{
    if(!patch || typeof patch!=='object')throw new Error('设置无效');
    for(const key of ['alwaysOnTop','locked','startOnLogin'])if(typeof patch[key]==='boolean')config[key]=patch[key];
    if(['agenda','month','todos'].includes(patch.widgetMode))config.widgetMode=patch.widgetMode;
    if(widgetWindow){widgetWindow.setAlwaysOnTop(!desktopAttached&&config.alwaysOnTop);widgetWindow.setMovable(!config.locked);widgetWindow.setResizable(!config.locked);}
    if(process.platform==='win32')app.setLoginItemSettings({openAtLogin:config.startOnLogin,path:process.env.PORTABLE_EXECUTABLE_FILE||process.execPath,args:['--background']});
    saveConfig();return {...config,pairingKey:undefined,desktopAttached};
  });
  ipcMain.handle('mw:minimize',event=>trusted(event).minimize());
  handle('mw:close-widget',()=>{widgetWindow?.hide();config.widgetVisible=false;saveConfig();});
  handle('mw:desktop-mode',setDesktopMode);
}
if(!app.requestSingleInstanceLock())app.quit();
else{
  app.on('second-instance',createMain);
  app.on('before-quit',()=>{quitting=true;backend?.server.close();});
  app.on('window-all-closed',()=>{});
  app.whenReady().then(async()=>{
    loadConfig();
    const {createSyncServer,lanAddresses}=await import(pathToFileURL(path.join(resourceRoot(),'sync-server/server.mjs')).href);
    backend=await createSyncServer({desktopRoot:path.join(resourceRoot(),'desktop'),dataFile:path.join(app.getPath('userData'),'tasks.json'),pairingKey:config.pairingKey});
    await new Promise((resolve,reject)=>{backend.server.once('error',reject);backend.server.listen(8787,'0.0.0.0',resolve);});
    origin='http://127.0.0.1:8787';handlers(lanAddresses);
    tray=new Tray(nativeImage.createFromPath(path.join(__dirname,'assets/icon.png')));tray.setToolTip('米斯特温德 · 桌面日程与同步');tray.on('double-click',createMain);trayMenu();
    if(!process.argv.includes('--background'))createMain();
    if(config.widgetVisible)createWidget();
  }).catch(error=>{dialog.showErrorBox('米斯特温德启动失败',error.code==='EADDRINUSE'?'8787 端口被占用，请关闭之前手动运行的同步服务，再打开应用。':error.message);quitting=true;app.quit();});
}
