const {contextBridge,ipcRenderer}=require('electron');
contextBridge.exposeInMainWorld('misterWind',Object.freeze({
  connection:()=>ipcRenderer.invoke('mw:connection'),
  openWidget:()=>ipcRenderer.invoke('mw:widget'),
  openMain:()=>ipcRenderer.invoke('mw:main'),
  settings:()=>ipcRenderer.invoke('mw:settings'),
  updateSettings:patch=>ipcRenderer.invoke('mw:update-settings',patch),
  minimize:()=>ipcRenderer.invoke('mw:minimize'),
  closeWidget:()=>ipcRenderer.invoke('mw:close-widget'),
  desktopMode:mode=>ipcRenderer.invoke('mw:desktop-mode',mode)
}));
