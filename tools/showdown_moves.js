// Saca de Pokémon Showdown (paquete npm "pokemon-showdown") los datos de
// combate de cada movimiento en una generación: tipo, categoría, potencia,
// precisión, PP, prioridad, objetivo, efecto secundario y características.
// Una generación por proceso (así cada una sale limpia).
//   uso: npm i pokemon-showdown && for g in 1 2 3 4 5; do
//          node tools/showdown_moves.js $g > <carpeta>/sd_moves_$g.json; done
// build_data.py los cruza con PokeAPI (ver MOVE_FIX allí).
const {Dex}=require('pokemon-showdown');
const g=+process.argv[2];
const D=Dex.mod('gen'+g), CUR=Dex.mod('gen9');
const out={};
for (const m of D.moves.all()){
  if (m.isNonstandard && m.isNonstandard!=='Past' && m.isNonstandard!=='Unobtainable') continue;
  if (m.num<=0 || m.num>559 || m.gen>g || m.isZ || m.isMax) continue;
  const c=CUR.moves.get(m.id);
  const sec=m.secondary?[m.secondary]:(m.secondaries||[]);
  const e={id:m.id, type:m.type, cat:m.category, bp:m.basePower, acc:m.accuracy, pp:m.pp, pri:m.priority, target:m.target,
    flags:Object.keys(m.flags).filter(k=>m.flags[k]).sort(),
    chance:sec.length?Math.max(...sec.map(s=>s.chance||100)):null};
  if (m.critRatio && m.critRatio>1) e.crit=m.critRatio;
  if (m.multihit) e.multihit=m.multihit;
  if (m.drain) e.drain=m.drain;
  if (m.recoil) e.recoil=m.recoil;
  if (m.ohko) e.ohko=true;
  if (m.damage) e.damage=m.damage;
  if (m.selfdestruct) e.selfdestruct=m.selfdestruct;
  if (m.willCrit) e.willCrit=true;
  // ¿Lo fija la generación (mods de Showdown) o viene heredado de los datos de hoy?
  e.own={};
  for (const [k,a,b] of [['type',m.type,c.type],['bp',m.basePower,c.basePower],['acc',m.accuracy,c.accuracy],
      ['pp',m.pp,c.pp],['pri',m.priority,c.priority],['target',m.target,c.target],['cat',m.category,c.category]])
    if (a!==b) e.own[k]=true;
  out[m.num]=e;
}
process.stdout.write(JSON.stringify(out));
