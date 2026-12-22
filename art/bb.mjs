import fs from 'node:fs';
import {once} from 'node:events';
const tabs=await (await fetch('http://127.0.0.1:19383/json/list')).json();
const socket=new WebSocket(tabs.find(t=>t.url.includes('blockbench/resources/app.asar/index.html')).webSocketDebuggerUrl);
await once(socket,'open');
let id=0;
async function run(expression){
  socket.send(JSON.stringify({id:++id,method:'Runtime.evaluate',params:{expression,awaitPromise:true,returnByValue:true}}));
  while(true){
    let reply=JSON.parse((await once(socket,'message'))[0].data);
    if(reply.id!==id)continue;
    if(reply.result.exceptionDetails)throw Error(reply.result.exceptionDetails.exception?.description);
    return reply.result.result.value;
  }
}
try {
  if(process.argv[2]==='preview')await (await import('./preview.mjs')).capture(run,fs);
  else if(process.argv[2])console.log(await run(process.argv[2]));
  else await (await import('./export.mjs')).build(run,fs);
}finally{socket.close()}
