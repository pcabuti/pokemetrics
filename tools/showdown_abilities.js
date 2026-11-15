// Saca de Pokémon Showdown (paquete npm "pokemon-showdown") cómo funciona cada
// habilidad en una generación (su "desc", en inglés; MIT). Una generación por proceso.
//   uso: for g in 3 4 5; do node tools/showdown_abilities.js $g > <carpeta>/sd_abilities_$g.json; done
// build_data.py los traduce con tools/ability_mechanics_es.json (clave: 12 primeros del SHA-1).
const {Dex}=require('pokemon-showdown');
const g=+process.argv[2];
const D=Dex.mod('gen'+g);
const out={};
for (const a of D.abilities.all()){
  if (a.num<=0 || a.num>164 || a.gen>g) continue;
  if (a.isNonstandard && a.isNonstandard!=='Past') continue;
  out[a.num]={id:a.id, desc:a.desc||a.shortDesc};
}
console.log(JSON.stringify(out));
