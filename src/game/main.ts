import './ui/styles.css';

import { runAiPlanning } from './sim/ai';
import { developAgri, developCommerce, pacify, recruit } from './sim/economy';
import { createJianghanCampaign } from './sim/scenario/jianghan';
import { clearSave, loadWorld, saveWorld } from './sim/save';
import {
  findPerson,
  poolFighting,
  poolTotal,
  postScore,
} from './sim/stats';
import {
  executeSortie,
  lockAndResolveDecade,
  setMarch,
  type SortieOrder,
} from './sim/turn';
import type { WorldState } from './sim/types';
import { MapView } from './ui/mapView';

function escapeHtml(value: string | number): string {
  return String(value)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

export function mountGame(root: HTMLElement): () => void {
  root.innerHTML = `
  <header class="topbar">
    <div class="brand">江汉风云</div>
    <div class="meta" id="meta"></div>
    <div class="row">
      <a class="btn" id="btn-download" href="/download.html">下载安装包</a>
      <button class="btn" id="btn-save">存档</button>
      <button class="btn" id="btn-load">读档</button>
      <button class="btn" id="btn-new">新局</button>
    </div>
  </header>
  <main class="stage">
    <canvas id="map"></canvas>
    <aside class="hud" id="hud"></aside>
  </main>
  <footer class="bottombar">
    <section class="log">
      <h3>战报与旬记</h3>
      <ul id="log"></ul>
    </section>
    <section class="actions" id="actions"></section>
  </footer>
`;

  let world: WorldState = loadWorld() ?? createJianghanCampaign('liu');
  const canvas = root.querySelector<HTMLCanvasElement>('#map')!;
  const map = new MapView(canvas, world);

  if (/Electron/i.test(navigator.userAgent)) {
    root.querySelector('#btn-download')?.remove();
  }

  function playerFaction() {
    return world.factions.find((f) => f.isPlayer)!;
  }

  function refreshMeta() {
    const pf = playerFaction();
    const season =
      world.season === 'spring'
        ? '春'
        : world.season === 'summer'
          ? '夏'
          : world.season === 'autumn'
            ? '秋'
            : '冬';
    const phase =
      world.phase === 'planning'
        ? '规划'
        : world.phase === 'resolving'
          ? '执行'
          : '结束';
    root.querySelector('#meta')!.innerHTML = `
    <span>第 ${world.year} 年 ${world.month} 月 · 第 ${world.decade} 旬 · 日 ${world.dayInDecade}/10</span>
    <span>${season} · ${world.weather === 'rain' ? '雨' : '晴'}</span>
    <span>玩家：${escapeHtml(pf.name)}</span>
    <span>阶段：${phase} ${world.result !== 'ongoing' ? `· ${escapeHtml(world.result)}` : ''}</span>
  `;
  }

  function refreshLog() {
    const ul = root.querySelector('#log')!;
    ul.innerHTML = world.events
      .slice(0, 40)
      .map((e) => `<li>[旬${e.decade}] ${escapeHtml(e.text)}</li>`)
      .join('');
  }

  function refreshHud() {
    const hud = root.querySelector('#hud')!;
    const sel = map.selected;
    if (!sel) {
      hud.innerHTML = `<h2>江汉争衡</h2><p class="hint">拖拽平移，滚轮缩放。点击城池或部队查看。战斗均在大地图结算，无战术小地图。</p>`;
      return;
    }
    if (sel.kind === 'city' && sel.id) {
      const city = world.cities.find((c) => c.id === sel.id)!;
      const fac = world.factions.find((f) => f.id === city.factionId);
      hud.innerHTML = `
      <h2>${escapeHtml(city.name)}</h2>
      <p>归属：${escapeHtml(fac?.name ?? city.factionId)}</p>
      <p>人口 ${city.population} · 民心 ${city.loyalty}</p>
      <p>金 ${city.gold} · 粮 ${city.food}</p>
      <p>农 ${city.agri} · 商 ${city.commerce} · 墙 ${city.wall}/${city.wallMax}</p>
      <p>训练 ${city.training} · 士气 ${city.morale}</p>
      <h3>兵种池（${poolTotal(city.pool)} / 容量）</h3>
      <p>骑 ${city.pool.cavalry} · 步 ${city.pool.infantry} · 枪 ${city.pool.spear}</p>
      <p>弓 ${city.pool.archer} · 攻城兵 ${city.pool.siege}</p>
      <p>伤兵合计 ${poolTotal(city.pool) - poolFighting(city.pool)}</p>
    `;
      return;
    }
    if (sel.kind === 'army' && sel.id) {
      const army = world.armies.find((a) => a.id === sel.id)!;
      const gen = findPerson(world.people, world.officers, army.generalId);
      hud.innerHTML = `
      <h2>野外部队</h2>
      <p>主将：${escapeHtml(gen?.name ?? '未知')} · 阵型 ${escapeHtml(army.formation)}</p>
      <p>坐标 (${army.hex.q},${army.hex.r}) · 粮 ${army.food}</p>
      <p>训练 ${army.training} · 士气 ${army.morale} · 疲劳 ${army.fatigue}</p>
      <h3>阵位</h3>
      ${army.slots
        .map(
          (s) =>
            `<p>${escapeHtml(s.slot)}：${escapeHtml(s.troop)} ${s.men}${s.wounded ? `（伤${s.wounded}）` : ''}</p>`,
        )
        .join('')}
    `;
      return;
    }
    hud.innerHTML = `<h2>地形格</h2><p>(${sel.hex?.q},${sel.hex?.r})</p><p class="hint">可作为出征或行军目标。</p>`;
  }

  function refreshActions() {
    const box = root.querySelector('#actions')!;
    const pf = playerFaction();
    const canPlan = world.phase === 'planning' && world.result === 'ongoing';

    const cities = world.cities.filter((c) => c.factionId === pf.id);
    const cityOpts = cities
      .map((c) => `<option value="${escapeHtml(c.id)}">${escapeHtml(c.name)}</option>`)
      .join('');

    box.innerHTML = `
    <h3>旬令</h3>
    <p class="hint">锁令后自动推演本旬十日，电脑势力同步行动。全部交战在大地图完成。</p>
    <div class="field"><label>内政城池</label><select id="civil-city">${cityOpts}</select></div>
    <div class="row">
      <button class="btn" id="act-agri" ${canPlan ? '' : 'disabled'}>垦殖</button>
      <button class="btn" id="act-commerce" ${canPlan ? '' : 'disabled'}>兴商</button>
      <button class="btn" id="act-pacify" ${canPlan ? '' : 'disabled'}>安民</button>
      <button class="btn" id="act-recruit" ${canPlan ? '' : 'disabled'}>征兵500</button>
    </div>
    <h3>出征编成</h3>
    <div class="field"><label>出发城</label><select id="sortie-city">${cityOpts}</select></div>
    <div class="field"><label>主将</label><select id="sortie-general"></select></div>
    <div class="field"><label>目标</label><input id="sortie-target" placeholder="点击地图选格，或输入 q,r" /></div>
    <div class="row">
      <button class="btn" id="act-sortie" ${canPlan ? '' : 'disabled'}>编队出征</button>
      <button class="btn" id="act-march" ${canPlan ? '' : 'disabled'}>选中部队行军到目标</button>
      <button class="btn primary" id="act-lock" ${canPlan ? '' : 'disabled'}>结束规划并推演本旬</button>
    </div>
  `;

    const fillGenerals = () => {
      const cityId = (root.querySelector('#sortie-city') as HTMLSelectElement).value;
      const generals = world.officers.filter(
        (o) => o.cityId === cityId && !o.armyId && !o.capturedBy,
      );
      const sel = root.querySelector('#sortie-general') as HTMLSelectElement;
      sel.innerHTML = generals
        .map((o) => {
          const p = world.people[o.personId]!;
          return `<option value="${escapeHtml(o.id)}">${escapeHtml(p.name)} 统${p.stats.lead}</option>`;
        })
        .join('');
    };
    fillGenerals();
    root.querySelector('#sortie-city')!.addEventListener('change', fillGenerals);

    const civilCity = () =>
      world.cities.find(
        (c) => c.id === (root.querySelector('#civil-city') as HTMLSelectElement).value,
      )!;

    const governorPerson = (cityId: string) => {
      const city = world.cities.find((c) => c.id === cityId)!;
      const gov = world.officers.find((o) => o.id === city.governorId);
      return gov ? world.people[gov.personId] : null;
    };

    root.querySelector('#act-agri')!.addEventListener('click', () => {
      const city = civilCity();
      if (city.gold < 120) return alert('金不足');
      city.gold -= 120;
      const p = governorPerson(city.id);
      developAgri(city, p ? postScore('agri', p.stats) : 40);
      afterAction(`${city.name}完成垦殖。`);
    });
    root.querySelector('#act-commerce')!.addEventListener('click', () => {
      const city = civilCity();
      if (city.gold < 120) return alert('金不足');
      city.gold -= 120;
      const p = governorPerson(city.id);
      developCommerce(city, p ? postScore('commerce', p.stats) : 40);
      afterAction(`${city.name}完成兴商。`);
    });
    root.querySelector('#act-pacify')!.addEventListener('click', () => {
      const city = civilCity();
      if (city.gold < 100 || city.food < 80) return alert('资源不足');
      city.gold -= 100;
      city.food -= 80;
      const p = governorPerson(city.id);
      pacify(city, p ? postScore('pacify', p.stats) : 40);
      afterAction(`${city.name}安民。`);
    });
    root.querySelector('#act-recruit')!.addEventListener('click', () => {
      const city = civilCity();
      const p = governorPerson(city.id);
      const r = recruit(city, p ? postScore('recruit', p.stats) : 40, 500, 'infantry');
      afterAction(r.men ? `${city.name}征召步兵 ${r.men}` : `${city.name}征兵失败`);
    });

    root.querySelector('#act-sortie')!.addEventListener('click', () => {
      const cityId = (root.querySelector('#sortie-city') as HTMLSelectElement).value;
      const generalId = (root.querySelector('#sortie-general') as HTMLSelectElement).value;
      const targetRaw = (root.querySelector('#sortie-target') as HTMLInputElement).value.trim();
      const target = parseTarget(targetRaw);
      if (!target) return alert('请设置目标格，例如 8,5 或先点击地图');
      const city = world.cities.find((c) => c.id === cityId)!;
      const order: SortieOrder = {
        type: 'sortie',
        cityId,
        generalId,
        strategistId:
          world.officers.find(
            (o) => o.cityId === cityId && o.id !== generalId && !o.armyId,
          )?.id ?? null,
        lieutenantIds: [],
        retinueIds: [],
        formation: 'balanced',
        troops: {
          infantry: Math.min(2000, city.pool.infantry),
          spear: Math.min(1000, city.pool.spear),
          cavalry: Math.min(800, city.pool.cavalry),
          archer: Math.min(800, city.pool.archer),
        },
        food: Math.min(city.food - 200, 900),
        target,
      };
      const err = executeSortie(world, order);
      if (err) alert(err);
      else afterAction('出征成功');
    });

    root.querySelector('#act-march')!.addEventListener('click', () => {
      if (map.selected?.kind !== 'army' || !map.selected.id) return alert('先选中己方部队');
      const targetRaw = (root.querySelector('#sortie-target') as HTMLInputElement).value.trim();
      const target = parseTarget(targetRaw);
      if (!target) return alert('请设置目标格');
      const err = setMarch(world, map.selected.id, target);
      if (err) alert(err);
      else afterAction('已设定行军路线');
    });

    root.querySelector('#act-lock')!.addEventListener('click', () => {
      runAiPlanning(world);
      lockAndResolveDecade(world, []);
      map.setWorld(world);
      refreshAll();
      const pfCity = world.cities.find((c) => c.factionId === pf.id);
      if (pfCity) map.focusHex(pfCity.hex);
    });
  }

  function parseTarget(raw: string): { q: number; r: number } | null {
    if (map.selected?.hex && !raw) return map.selected.hex;
    const m = raw.match(/(-?\d+)\s*,\s*(-?\d+)/);
    if (!m) return map.selected?.hex ?? null;
    return { q: Number(m[1]), r: Number(m[2]) };
  }

  function afterAction(text: string) {
    world.events.unshift({
      day: world.dayInDecade,
      decade: world.decade,
      text,
      kind: 'info',
    });
    map.setWorld(world);
    refreshAll();
  }

  function refreshAll() {
    refreshMeta();
    refreshLog();
    refreshHud();
    refreshActions();
  }

  map.onSelect = (sel) => {
    if (sel?.hex) {
      const input = root.querySelector('#sortie-target') as HTMLInputElement | null;
      if (input) input.value = `${sel.hex.q},${sel.hex.r}`;
    }
    refreshHud();
  };

  const onSave = () => {
    saveWorld(world);
    afterAction('已存档到浏览器本地。');
  };
  const onLoad = () => {
    const w = loadWorld();
    if (!w) return alert('没有存档');
    world = w;
    map.setWorld(world);
    refreshAll();
  };
  const onNew = () => {
    clearSave();
    world = createJianghanCampaign('liu');
    map.setWorld(world);
    map.focusHex(world.cities.find((c) => c.id === 'xiangyang')!.hex);
    refreshAll();
  };

  root.querySelector('#btn-save')!.addEventListener('click', onSave);
  root.querySelector('#btn-load')!.addEventListener('click', onLoad);
  root.querySelector('#btn-new')!.addEventListener('click', onNew);

  map.focusHex(world.cities.find((c) => c.id === 'xiangyang')!.hex);
  refreshAll();

  return () => {
    root.replaceChildren();
  };
}
