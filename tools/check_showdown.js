// Compara tipos, stats y habilidades de cada generación del fichero de datos
// con los de Pokémon Showdown (@pkmn/dex). Una generación por proceso: la
// librería mezcla datos entre generaciones si se piden varias seguidas.
//   uso: npm i @pkmn/dex && for g in 1 2 3 4 5; do
//          node tools/check_showdown.js app/src/main/assets/pokedex.json <carpeta CSV de PokeAPI> $g; done
// Diferencias conocidas y aceptadas: frillish-male/jellicent-male (otro nombre en Showdown).
const {Dex}=require('@pkmn/dex');
const fs=require('fs');
const data=JSON.parse(fs.readFileSync(process.argv[2],'utf8'));
const csv=f=>fs.readFileSync(process.argv[3]+'/'+f+'.csv','utf8').trim().split('\n').slice(1).map(l=>l.split(','));
const abil={}; for(const r of csv('abilities')) abil[r[0]]=r[1].replace(/-/g,'');
const pk={}; for (const r of csv('pokemon')) pk[r[0]]=r[1];
const id=s=>s.toLowerCase().replace(/[^a-z0-9]/g,'');
let diffs=0, checked=0;
for (const e of data.pokemon){
  for (const v of e.var){
    for (let g=v.g[0]; g<=v.g[1]; g++){ if (g!==+process.argv[4]) continue;
      const D=Dex.forGen(g);
      const sdId = id(pk[e.id]).replace('redstriped','');
      let s=D.species.get(sdId);
      if(!s || !s.exists){ console.log('NO EXISTE en showdown', g, pk[e.id], sdId); diffs++; continue; }
      checked++;
      const st=[s.baseStats.hp,s.baseStats.atk,s.baseStats.def,s.baseStats.spa,s.baseStats.spd,s.baseStats.spe];
      const types=s.types.map(t=>t.toLowerCase());
      const ab=Object.entries(s.abilities).filter(([k,a])=> g>=3 && k!=='S' && !(k==='H' && g<5) && D.abilities.get(a).gen<=g).map(([k,a])=>id(a)).sort();
      const myab=(v.a||[]).map(x=>abil[x[0]]).sort();
      const pr=[];
      if (JSON.stringify(st)!==JSON.stringify(v.s)) pr.push('stats '+JSON.stringify(v.s)+' vs '+JSON.stringify(st));
      if (JSON.stringify(types)!==JSON.stringify(v.t)) pr.push('types '+v.t+' vs '+types);
      if (JSON.stringify(ab)!==JSON.stringify(myab)) pr.push('abil '+myab+' vs '+ab);
      if (pr.length){ diffs++; console.log(g, pk[e.id], pr.join(' | ')); }
    }
  }
}
console.log('comprobados', checked, 'diferencias', diffs);
