import { hexKey, hexToPixel, neighbors, parseHexKey, pixelToHex } from '../sim/hex';
import type { Hex, Terrain, WorldState } from '../sim/types';

const TERRAIN_FILL: Record<Terrain, string> = {
  plain: '#6f8f5d',
  forest: '#3f6a48',
  hill: '#8b7a4e',
  pass: '#7a6a55',
  wetland: '#5f7d62',
  city: '#c4a46a',
  gate: '#9a7a52',
  camp: '#7d6a48',
  fort: '#6a5a44',
  peak: '#4a453c',
  water: '#3e7f8c',
};

export class MapView {
  canvas: HTMLCanvasElement;
  ctx: CanvasRenderingContext2D;
  world: WorldState;
  camX = 120;
  camY = 80;
  scale = 1;
  hexSize = 28;
  dragging = false;
  lastX = 0;
  lastY = 0;
  downX = 0;
  downY = 0;
  selected: { kind: 'city' | 'army' | 'hex'; id?: string; hex?: Hex } | null = null;
  onSelect: ((sel: MapView['selected']) => void) | null = null;

  constructor(canvas: HTMLCanvasElement, world: WorldState) {
    this.canvas = canvas;
    this.ctx = canvas.getContext('2d')!;
    this.world = world;
    this.resize();
    window.addEventListener('resize', () => this.resize());
    this.bindInput();
  }

  setWorld(world: WorldState) {
    this.world = world;
    this.draw();
  }

  resize() {
    const parent = this.canvas.parentElement!;
    const dpr = window.devicePixelRatio || 1;
    this.canvas.width = parent.clientWidth * dpr;
    this.canvas.height = parent.clientHeight * dpr;
    this.ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    this.draw();
  }

  bindInput() {
    this.canvas.addEventListener('pointerdown', (e) => {
      this.dragging = true;
      this.canvas.classList.add('dragging');
      this.lastX = e.clientX;
      this.lastY = e.clientY;
      this.downX = e.clientX;
      this.downY = e.clientY;
      this.canvas.setPointerCapture(e.pointerId);
    });
    this.canvas.addEventListener('pointermove', (e) => {
      if (!this.dragging) return;
      this.camX += e.clientX - this.lastX;
      this.camY += e.clientY - this.lastY;
      this.lastX = e.clientX;
      this.lastY = e.clientY;
      this.draw();
    });
    this.canvas.addEventListener('pointerup', (e) => {
      const moved =
        Math.hypot(e.clientX - this.downX, e.clientY - this.downY) > 8;
      this.dragging = false;
      this.canvas.classList.remove('dragging');
      if (!moved) this.handleClick(e.clientX, e.clientY);
    });
    this.canvas.addEventListener('wheel', (e) => {
      e.preventDefault();
      const rect = this.canvas.getBoundingClientRect();
      const mx = e.clientX - rect.left;
      const my = e.clientY - rect.top;
      const before = 1 / this.scale;
      const next = Math.min(2.2, Math.max(0.55, this.scale * (e.deltaY < 0 ? 1.1 : 0.9)));
      // zoom toward cursor
      const worldX = (mx - this.camX) / this.scale;
      const worldY = (my - this.camY) / this.scale;
      this.scale = next;
      this.camX = mx - worldX * this.scale;
      this.camY = my - worldY * this.scale;
      void before;
      this.draw();
    }, { passive: false });
  }

  handleClick(clientX: number, clientY: number) {
    const rect = this.canvas.getBoundingClientRect();
    const x = (clientX - rect.left - this.camX) / this.scale;
    const y = (clientY - rect.top - this.camY) / this.scale;
    const hex = pixelToHex(x, y, this.hexSize);

    const army = this.world.armies.find(
      (a) => a.status !== 'disbanded' && a.hex.q === hex.q && a.hex.r === hex.r,
    );
    if (army) {
      this.selected = { kind: 'army', id: army.id, hex };
      this.onSelect?.(this.selected);
      this.draw();
      return;
    }
    const city = this.world.cities.find((c) => c.hex.q === hex.q && c.hex.r === hex.r);
    if (city) {
      this.selected = { kind: 'city', id: city.id, hex };
      this.onSelect?.(this.selected);
      this.draw();
      return;
    }
    this.selected = { kind: 'hex', hex };
    this.onSelect?.(this.selected);
    this.draw();
  }

  draw() {
    const ctx = this.ctx;
    const w = this.canvas.clientWidth;
    const h = this.canvas.clientHeight;
    ctx.clearRect(0, 0, w, h);

    // parchment wash
    const g = ctx.createLinearGradient(0, 0, w, h);
    g.addColorStop(0, '#1a2a20');
    g.addColorStop(1, '#0e1712');
    ctx.fillStyle = g;
    ctx.fillRect(0, 0, w, h);

    ctx.save();
    ctx.translate(this.camX, this.camY);
    ctx.scale(this.scale, this.scale);

    for (const [key, terrain] of Object.entries(this.world.map.hexes)) {
      const hex = parseHexKey(key);
      this.drawHex(hex, terrain);
    }

    // roads/edges
    ctx.lineWidth = 2;
    for (const edge of this.world.map.edges) {
      const a = hexToPixel(edge.a, this.hexSize);
      const b = hexToPixel(edge.b, this.hexSize);
      ctx.strokeStyle =
        edge.kind === 'road'
          ? 'rgba(198,161,91,0.55)'
          : edge.kind === 'bridge'
            ? 'rgba(230,210,160,0.8)'
            : edge.kind === 'ferry'
              ? 'rgba(120,180,190,0.7)'
              : 'rgba(80,120,140,0.4)';
      ctx.beginPath();
      ctx.moveTo(a.x, a.y);
      ctx.lineTo(b.x, b.y);
      ctx.stroke();
    }

    for (const city of this.world.cities) {
      this.drawCity(city.id);
    }
    for (const army of this.world.armies.filter((a) => a.status !== 'disbanded')) {
      this.drawArmy(army.id);
    }

    if (this.selected?.hex) {
      const p = hexToPixel(this.selected.hex, this.hexSize);
      ctx.strokeStyle = '#e7c56a';
      ctx.lineWidth = 2;
      this.pathHex(p.x, p.y, this.hexSize - 2);
      ctx.stroke();
    }

    ctx.restore();
  }

  drawHex(hex: Hex, terrain: Terrain) {
    const p = hexToPixel(hex, this.hexSize);
    const ctx = this.ctx;
    ctx.beginPath();
    this.pathHex(p.x, p.y, this.hexSize - 1);
    ctx.fillStyle = TERRAIN_FILL[terrain];
    ctx.fill();
    ctx.strokeStyle = 'rgba(20,28,18,0.25)';
    ctx.lineWidth = 1;
    ctx.stroke();

    // soft height cue
    if (terrain === 'hill' || terrain === 'pass') {
      ctx.fillStyle = 'rgba(255,255,255,0.08)';
      ctx.beginPath();
      this.pathHex(p.x, p.y - 3, this.hexSize - 8);
      ctx.fill();
    }
  }

  pathHex(x: number, y: number, size: number) {
    const ctx = this.ctx;
    for (let i = 0; i < 6; i++) {
      const angle = (Math.PI / 180) * (60 * i - 30);
      const px = x + size * Math.cos(angle);
      const py = y + size * Math.sin(angle);
      if (i === 0) ctx.moveTo(px, py);
      else ctx.lineTo(px, py);
    }
    ctx.closePath();
  }

  drawCity(cityId: string) {
    const city = this.world.cities.find((c) => c.id === cityId)!;
    const faction = this.world.factions.find((f) => f.id === city.factionId);
    const p = hexToPixel(city.hex, this.hexSize);
    const ctx = this.ctx;
    ctx.fillStyle = faction?.color ?? '#888';
    ctx.beginPath();
    ctx.arc(p.x, p.y - 4, 10, 0, Math.PI * 2);
    ctx.fill();
    ctx.strokeStyle = '#f0e2b0';
    ctx.lineWidth = 2;
    ctx.stroke();
    ctx.fillStyle = '#f4efd8';
    ctx.font = '12px "Noto Serif SC", serif';
    ctx.textAlign = 'center';
    ctx.fillText(city.name, p.x, p.y + 22);
    ctx.font = '10px "Noto Serif SC", serif';
    ctx.fillStyle = 'rgba(244,239,216,0.85)';
    ctx.fillText(`墙${city.wall}`, p.x, p.y + 34);
  }

  drawArmy(armyId: string) {
    const army = this.world.armies.find((a) => a.id === armyId)!;
    const faction = this.world.factions.find((f) => f.id === army.factionId);
    const p = hexToPixel(army.hex, this.hexSize);
    const ctx = this.ctx;
    const men = army.slots.reduce((n, s) => n + s.men, 0);
    ctx.fillStyle = faction?.color ?? '#444';
    ctx.beginPath();
    ctx.moveTo(p.x, p.y - 14);
    ctx.lineTo(p.x + 10, p.y + 6);
    ctx.lineTo(p.x - 10, p.y + 6);
    ctx.closePath();
    ctx.fill();
    ctx.strokeStyle = '#efe6c8';
    ctx.stroke();
    ctx.fillStyle = '#efe6c8';
    ctx.font = '10px sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText(String(men), p.x, p.y + 18);
  }

  focusHex(hex: Hex) {
    const p = hexToPixel(hex, this.hexSize);
    this.camX = this.canvas.clientWidth / 2 - p.x * this.scale;
    this.camY = this.canvas.clientHeight / 2 - p.y * this.scale;
    this.draw();
  }

  /** Debug helper to ensure neighbors exist for pathing visuals */
  highlightReach(hex: Hex) {
    void neighbors;
    void hexKey;
    void hex;
  }
}
