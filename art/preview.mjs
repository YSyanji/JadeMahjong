import {fileURLToPath} from 'node:url';
export async function capture(run,fs){
  process.chdir(fileURLToPath(new URL('../',import.meta.url)));
  const models={};
  for(const name of ['table','chair',...Array.from({length:35},(_,i)=>'tile_'+i)])
    models[name]=JSON.parse(fs.readFileSync(`models/${name}.bbmodel`));
  const result=await run(`(${layout.toString()})(${JSON.stringify(models)})`);
  for(const [id,png] of Object.entries(result))fs.writeFileSync(id+'.png',Buffer.from(png.split(',')[1],'base64'));
}
async function layout(models){
  newProject(Formats.free);
  Project.texture_width=Project.texture_height=16;
  const textures={};
  for(const data of Object.values(models)){
    const src=data.textures[0];
    if(textures[src.name])continue;
    const t=new Texture({name:src.name});
    textures[src.name]=t;
    t.fromDataURL(src.source).add(false);
    await t.img.decode();t.saved=true;
    t.uv_width=t.uv_height=16;
  }
  function place(name,s,x,y,z,scale,flat=false){
    const data=models[name],texture=textures[data.textures[0].name];
    const group=new Group({name}).init();
    for(const elem of data.elements){
      const convert=arr=>arr.map((v,i)=>(v-8)*scale[i]);
      const cube=new Cube({name:elem.name,from:convert(elem.from),to:convert(elem.to),autouv:0,box_uv:false}).addTo(group).init();
      for(const side in cube.faces){
        cube.faces[side].texture=texture.uuid;
        cube.faces[side].uv=elem.faces[side].uv.slice();
      }
    }
    for(let i=0;i<s;i++)[x,z]=[z,-x];
    group.origin=[0,0,0];
    group.rotation=[flat?90:0,s*90+180,0];
    for(const cube of group.children){
      for(const p of [cube.from,cube.to,cube.origin]){p[0]+=x*16;p[1]+=y*16;p[2]+=z*16;}
    }
    group.origin=[x*16,y*16,z*16];
  }
  place('table',0,0,.5,0,[16/6.6,16/6.6,16/6.6]);
  for(let s=0;s<4;s++){
    place('chair',s,0,.75,3.36,[1,1,1]);
    for(let i=0;i<13;i++)place('tile_'+((i*3+s)%34),s,(i-6)*.224,1.2,1.82,[.308,.386,.35]);
    for(let i=0;i<6;i++)place('tile_'+(i+6*s),s,(i-2.5)*.17,1.042,.75,[.225,.205,.18],true);
  }
  Canvas.updateAll();
  const render=async(position,target)=>{
    const p=Preview.selected;
    p.loadAnglePreset({position,target,projection:'perspective',focal_length:42});
    p.controls.update();
    await new Promise(r=>requestAnimationFrame(()=>requestAnimationFrame(r)));
    return new Promise(r=>p.screenshot({crop:true},r));
  };
  const overview=await render([100,120,-146],[0,9,0]);
  const detail=await render([3,30,-51],[0,19,-23]);
  Project.saved=true;await Project.close(true);
  return {overview,detail};
}
