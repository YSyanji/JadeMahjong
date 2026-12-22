// Run in an isolated Blockbench desktop instance, with a localhost debug port of 19383.
import {fileURLToPath} from 'node:url';
export async function build(run,fs){
  process.chdir(fileURLToPath(new URL('../',import.meta.url)));
  const root='resources/assets/jade_mahjong';
  for(const dir of ['models',root+'/models/item',root+'/items'])fs.mkdirSync(dir,{recursive:true});
  for(const name of ['table','chair',...Array.from({length:35},(_,i)=>'tile_'+i)]){
    const skin=name.startsWith('tile')?name:'rosewood';
    const bitmap=fs.readFileSync(`${root}/textures/item/${skin}.png`,'base64');
    const res=await run(`(${sculpt.toString()})('${name}','${skin}','${bitmap}')`);
    if(!res.source.textures[0].source?.includes('base64')||!res.model.elements.length)throw Error(name);
    fs.writeFileSync(`models/${name}.bbmodel`,JSON.stringify(res.source));
    res.model.textures={'0':`jade_mahjong:item/${skin}`,particle:'#0'};
    fs.writeFileSync(`${root}/models/item/${name}.json`,JSON.stringify(res.model));
    fs.writeFileSync(`${root}/items/${name}.json`,JSON.stringify({model:{type:'minecraft:model',model:`jade_mahjong:item/${name}`}}));
    console.log(name,res.model.elements.length);
  }
}
async function sculpt(name,skin,bitmap){
  newProject(Formats.java_block);
  Project.name=name; Project.box_uv=false;
  Project.texture_width=Project.texture_height=16;
  const tex=new Texture({id:'0',name:skin+'.png',namespace:'jade_mahjong',folder:'item'});
  tex.fromDataURL('data:image/png;base64,'+bitmap).add(false);
  await tex.img.decode();
  tex.saved=true;
  const mat={felt:[0,0,8,8],wood:[8,.05,16,1.95],dark:[8,2.05,16,3.95],
    edge:[8,4.05,16,5.95],gold:[8,6.05,16,7.95],jade:[0,8,8,12],red:[0,12,8,16],seal:[8,8,16,16]};
  const groups={};
  function cube(group,x,y,z,w,h,d,key,over={}){
    const parent=groups[group]??=new Group({name:group}).init();
    const scale=name=='table'?6.6:name=='chair'?16:1;
    const mid=name=='table'?.5:name=='chair'?.75:0;
    const point=k=>[x+k*w/2,y-mid+k*h/2,z+k*d/2].map(v=>+(8+v*scale).toFixed(5));
    const elem=new Cube({name:key,from:point(-1),to:point(1),autouv:0,box_uv:false}).addTo(parent).init();
    for(const [side,face] of Object.entries(elem.faces)){
      face.texture=tex.uuid;
      face.uv=mat[over[side]??key].slice();
    }
    elem.mapAutoUV();
  }
  if(name=='table'){
    cube('桌面',0,.84,0,4.81,.225,4.81,'wood');
    cube('桌面',0,.969,0,4.14,.062,4.14,'jade',{up:'felt'});
    cube('束腰',0,.704,0,4.74,.065,4.74,'dark');
    cube('束腰',0,.75,0,4.82,.024,4.82,'gold');
    for(const a of [-1,1]){
      for(const b of [-1,1]){
        const x=a*2.12,z=b*2.12;
        for(const [y,w,h,m] of [[.05,.33,.1,'dark'],[.125,.31,.05,'gold'],[.345,.27,.39,'wood'],[.561,.31,.05,'edge'],[.604,.35,.036,'gold'],[.653,.36,.068,'dark']])
          cube('马蹄腿',x,y,z,w,h,w,m);
        cube('包角',a*2.24,.978,b*2.24,.345,.076,.345,'gold',{up:'seal'});
      }
      for(const flip of [0,1]){
        function rail(g,x,y,z,w,h,d,k,faces){
          cube(g,flip?z*a:x,y,flip?x:z*a,flip?d:w,h,flip?w:d,k,faces);
        }
        rail('桌沿',0,.981,2.24,4.135,.068,.343,'wood');
        for(const r of [2.09,2.384])rail('嵌铜',0,1.016,r,4.135,.008,.022,'gold');
        rail('牙板',0,.584,2.12,3.99,.19,.126,'wood');
        rail('牙板',0,.49,2.12,3.99,.035,.143,'edge');
        for(const s of [-1,1]){
          rail('回纹',s*1.72,.434,2.12,.57,.085,.105,'dark');
          rail('回纹',s*1.896,.36,2.12,.18,.1,.105,'dark');
          rail('回纹',s*1.49,.414,2.12,.057,.118,.11,'gold');
        }
      }
    }
  }else if(name=='chair'){
    for(const a of [-1,1]){
      for(const b of [-1,1]){
        cube('椅腿',.344*a,.25,.33*b,.095,.50,.095,'wood');
        cube('脚套',.344*a,.055,.33*b,.106,.066,.106,'gold');
      }
      cube('横枨',.344*a,.196,0,.05,.054,.65,'dark');
      cube('横枨',0,.138,.33*a,.675,.055,.054,'edge');
      cube('靠背',.344*a,1.005,-.33,.094,.96,.098,'wood');
      cube('靠背',.344*a,1.359,-.33,.101,.044,.106,'gold');
      cube('扶手',.346*a,.918,-.017,.096,.065,.685,'edge');
      cube('扶手',.346*a,.735,.226,.054,.32,.06,'wood');
      cube('扶手',.346*a,.853,.226,.067,.045,.073,'gold');
    }
    cube('座框',0,.497,0,.844,.104,.825,'wood');
    cube('座框',0,.535,0,.854,.019,.835,'gold');
    cube('软垫',0,.582,.035,.661,.085,.635,'jade');
    cube('软垫',0,.625,.035,.603,.025,.593,'jade');
    cube('靠背',0,1.435,-.33,.896,.1,.14,'edge');
    cube('靠背',0,1.387,-.33,.746,.026,.143,'gold');
    cube('靠背',0,.834,-.33,.69,.083,.092,'dark');
    cube('花窗',0,1.128,-.33,.396,.527,.066,'wood',{north:'seal',south:'seal'});
    for(const a of [-1,1])cube('花窗',a*.248,1.113,-.33,.038,.53,.04,'edge');
  }else{
    for(const [i,k] of ['ivory','sand','green','jade','gold','rim'].entries())mat[k]=[i*2.5+.3,13.3,i*2.5+2,15.7];
    mat.face=[0,0,8,12];mat.back=[8,0,16,12];
    cube('玉牌',0,0,-.86,11,15.5,4.68,'ivory');
    cube('玉牌',0,0,-.86,10.5,16,4.68,'ivory');
    cube('牌面',0,0,-3.35,10.45,15.35,.3,'rim',{north:'face'});
    cube('夹金',0,0,1.585,10.94,15.72,.21,'gold');
    cube('翠背',0,0,2.45,11,15.5,1.52,'green');
    cube('翠背',0,0,2.45,10.5,16,1.52,'jade');
    cube('翠背',0,0,3.355,10.45,15.35,.29,'green',{south:'back'});
  }
  Canvas.updateAll();
  const source=Codecs.project.compile({raw:true,bitmaps:true,absolute_paths:false});
  const model=Codecs.java_block.compile({raw:true,groups:false,cube_name:false});
  Project.saved=true;
  await Project.close(true);
  return {source,model};
}
