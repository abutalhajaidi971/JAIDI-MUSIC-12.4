/* JAIDI MUSIC v12.0 — Welding Arc & Sparks Canvas Engine
 * Supports 3 theme-adaptive seekbar styles:
 *   - waveform: vertical bars above a sleek horizontal track line + glowing thumb (Screenshot 2)
 *   - classic: sleek horizontal line + glowing circular thumb
 *   - welding: realistic electric arc core flash + 10-14 flying golden-orange sparks with gravity
 */
(function (global) {
  'use strict';

  function getThemePalette(theme) {
    if (theme === 'extra-black') {
      return {
        played: '#00E5FF',
        playedHighlight: '#FFFFFF',
        unplayed: '#2A2A2A',
        barUnplayed: '#2A2A2A',
        arcCore: '#FFFFFF',
        arcHalo: '#00E5FF',
        ember: '#FF8F00',
      };
    }
    if (theme === 'white') {
      return {
        played: '#0284C7',
        playedHighlight: '#0F172A',
        unplayed: '#CBD5E1',
        barUnplayed: '#CBD5E1',
        arcCore: '#FFFFFF',
        arcHalo: '#0284C7',
        ember: '#EA580C',
      };
    }
    return {
      played: '#00E5FF',
      playedHighlight: '#FFFFFF',
      unplayed: 'rgba(220, 230, 255, 0.24)',
      barUnplayed: 'rgba(136, 146, 176, 0.34)',
      arcCore: '#FFFFFF',
      arcHalo: '#00E5FF',
      ember: '#FFB300',
    };
  }

  var SPARK_COLORS = ['#FFF8E1', '#FFB300', '#FF6D00'];

  function createEngine(canvas, options) {
    var ctx = canvas.getContext('2d');
    if (!ctx) return { update: function () {}, destroy: function () {} };

    var state = {
      progress: (options && options.progress) || 0,
      isPlaying: Boolean(options && options.isPlaying),
      theme: (options && options.theme) || 'default',
      style: (options && options.style) || 'waveform',
      waveform: (options && options.waveform) || [],
    };

    var sparks = [];
    var rafId = null;
    var lastTime = performance.now();
    var emitAccum = 0;
    var width = 0;
    var height = 0;
    var dpr = Math.min(global.devicePixelRatio || 1, 2);

    function resize() {
      var rect = canvas.getBoundingClientRect();
      width = Math.max(120, Math.floor(rect.width));
      height = Math.max(52, Math.floor(rect.height));
      dpr = Math.min(global.devicePixelRatio || 1, 2);
      canvas.width = Math.floor(width * dpr);
      canvas.height = Math.floor(height * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    }

    function spawnSpark(x, y) {
      var angleDeg = 18 + Math.random() * 144;
      if (Math.random() < 0.3) {
        angleDeg = -22 - Math.random() * 136;
      }
      var rad = (angleDeg * Math.PI) / 180;
      var speed = 44 + Math.random() * 130;
      var color = SPARK_COLORS[Math.floor(Math.random() * SPARK_COLORS.length)];
      sparks.push({
        x: x + (Math.random() - 0.5) * 3,
        y: y + (Math.random() - 0.5) * 2,
        vx: Math.cos(rad) * speed,
        vy: Math.sin(rad) * speed,
        life: 0,
        maxLife: 0.28 + Math.random() * 0.44,
        len: 4 + Math.random() * 9.5,
        size: 1.0 + Math.random() * 1.15,
        color: color,
      });
    }

    function drawThumb(x, y, palette, ringColor) {
      var glow = ctx.createRadialGradient(x, y, 2, x, y, 13);
      glow.addColorStop(0, state.theme === 'white' ? 'rgba(2,132,199,0.45)' : 'rgba(0,229,255,0.55)');
      glow.addColorStop(1, 'rgba(0,229,255,0)');
      ctx.fillStyle = glow;
      ctx.beginPath();
      ctx.arc(x, y, 13, 0, Math.PI * 2);
      ctx.fill();

      ctx.fillStyle = '#FFFFFF';
      ctx.beginPath();
      ctx.arc(x, y, 7.2, 0, Math.PI * 2);
      ctx.fill();

      ctx.strokeStyle = ringColor || palette.played;
      ctx.lineWidth = 2.6;
      ctx.stroke();
    }

    function drawFrame(now) {
      var dt = Math.min(0.05, Math.max(0.001, (now - lastTime) / 1000));
      lastTime = now;
      if (width === 0 || height === 0) resize();

      var padX = 12;
      var trackW = Math.max(40, width - padX * 2);
      var p = Math.max(0, Math.min(1, state.progress));
      var headX = padX + trackW * p;
      var palette = getThemePalette(state.theme);

      ctx.clearRect(0, 0, width, height);

      if (state.style === 'waveform') {
        var bars = state.waveform && state.waveform.length ? state.waveform : [];
        var count = bars.length || 48;
        var gap = 3;
        var barW = Math.max(2.2, (trackW - gap * (count - 1)) / count);
        var lineY = Math.round(height - 15);
        var maxBarH = Math.max(16, lineY - 14);

        for (var i = 0; i < count; i++) {
          var amp = bars.length ? bars[i] : 0.25 + Math.abs(Math.sin(i * 0.45)) * 0.65;
          var bh = Math.max(5, Math.min(maxBarH, amp * maxBarH));
          var bx = padX + i * (barW + gap);
          var by = lineY - 11 - bh / 2;
          // Anchor waveform centered vertically above track line
          var topY = Math.max(4, lineY - 10 - maxBarH);
          var centerBarY = topY + maxBarH / 2 - bh / 2;
          var ratio = (bx + barW / 2 - padX) / trackW;
          ctx.fillStyle = ratio <= p ? palette.played : palette.barUnplayed;
          ctx.beginPath();
          if (typeof ctx.roundRect === 'function') {
            ctx.roundRect(bx, centerBarY, barW, bh, barW / 2);
          } else {
            ctx.rect(bx, by, barW, bh);
          }
          ctx.fill();
        }

        // Sleek horizontal seekbar line below waveform (Screenshot 2)
        ctx.lineCap = 'round';
        ctx.strokeStyle = palette.unplayed;
        ctx.lineWidth = 3.8;
        ctx.beginPath();
        ctx.moveTo(padX, lineY);
        ctx.lineTo(padX + trackW, lineY);
        ctx.stroke();

        ctx.strokeStyle = palette.played;
        ctx.lineWidth = 3.8;
        ctx.beginPath();
        ctx.moveTo(padX, lineY);
        ctx.lineTo(headX, lineY);
        ctx.stroke();

        drawThumb(headX, lineY, palette, palette.played);
      } else if (state.style === 'classic') {
        var trackY = Math.round(height * 0.5);
        ctx.lineCap = 'round';
        ctx.strokeStyle = palette.unplayed;
        ctx.lineWidth = 4.2;
        ctx.beginPath();
        ctx.moveTo(padX, trackY);
        ctx.lineTo(padX + trackW, trackY);
        ctx.stroke();

        ctx.strokeStyle = palette.played;
        ctx.lineWidth = 4.2;
        ctx.beginPath();
        ctx.moveTo(padX, trackY);
        ctx.lineTo(headX, trackY);
        ctx.stroke();

        drawThumb(headX, trackY, palette, palette.played);
      } else {
        // Welding Spark Seekbar
        var weldY = Math.round(height * 0.48);
        ctx.lineCap = 'round';
        ctx.strokeStyle = palette.unplayed;
        ctx.lineWidth = 3.6;
        ctx.beginPath();
        ctx.moveTo(padX, weldY);
        ctx.lineTo(padX + trackW, weldY);
        ctx.stroke();

        var seamGrad = ctx.createLinearGradient(padX, weldY, Math.max(padX + 1, headX), weldY);
        seamGrad.addColorStop(0, palette.played);
        seamGrad.addColorStop(0.75, palette.played);
        seamGrad.addColorStop(1, state.theme === 'white' ? palette.playedHighlight : '#FFFFFF');
        ctx.strokeStyle = seamGrad;
        ctx.lineWidth = 4;
        ctx.beginPath();
        ctx.moveTo(padX, weldY);
        ctx.lineTo(headX, weldY);
        ctx.stroke();

        if (state.isPlaying) {
          emitAccum += dt;
          while (sparks.length < 13 && emitAccum >= 0.03) {
            emitAccum -= 0.03;
            spawnSpark(headX, weldY);
          }
          if (sparks.length < 10) spawnSpark(headX, weldY);
        }

        for (var s = sparks.length - 1; s >= 0; s--) {
          var sp = sparks[s];
          sp.life += dt;
          if (sp.life >= sp.maxLife) {
            sparks.splice(s, 1);
            continue;
          }
          sp.vy += 265 * dt;
          sp.vx *= 1 - 0.85 * dt;
          sp.x += sp.vx * dt;
          sp.y += sp.vy * dt;

          var t = 1 - sp.life / sp.maxLife;
          var alpha = state.isPlaying ? t : t * 0.55;
          var speed = Math.hypot(sp.vx, sp.vy) || 1;
          var dx = (sp.vx / speed) * sp.len * (0.45 + 0.55 * t);
          var dy = (sp.vy / speed) * sp.len * (0.45 + 0.55 * t);

          ctx.save();
          ctx.globalAlpha = Math.max(0, Math.min(1, alpha));
          ctx.strokeStyle = sp.color;
          ctx.lineWidth = sp.size;
          ctx.lineCap = 'round';
          ctx.beginPath();
          ctx.moveTo(sp.x, sp.y);
          ctx.lineTo(sp.x - dx, sp.y - dy);
          ctx.stroke();

          ctx.fillStyle = '#FFF8E1';
          ctx.beginPath();
          ctx.arc(sp.x, sp.y, sp.size * 0.58, 0, Math.PI * 2);
          ctx.fill();
          ctx.restore();
        }

        var flicker = state.isPlaying ? 0.88 + Math.sin(now * 0.043) * 0.08 + Math.random() * 0.1 : 1;
        var haloRadius = (state.isPlaying ? 19 : 11) * flicker;
        var haloGrad = ctx.createRadialGradient(headX, weldY, 0.5, headX, weldY, haloRadius);
        if (state.isPlaying) {
          haloGrad.addColorStop(0, 'rgba(255, 255, 255, 1)');
          haloGrad.addColorStop(0.28, 'rgba(0, 229, 255, 0.94)');
          haloGrad.addColorStop(0.62, state.theme === 'white' ? 'rgba(2, 132, 199, 0.35)' : 'rgba(0, 229, 255, 0.34)');
          haloGrad.addColorStop(1, 'rgba(0, 229, 255, 0)');
        } else {
          haloGrad.addColorStop(0, 'rgba(255, 248, 225, 0.9)');
          haloGrad.addColorStop(0.35, 'rgba(255, 179, 0, 0.42)');
          haloGrad.addColorStop(1, 'rgba(255, 109, 0, 0)');
        }
        ctx.fillStyle = haloGrad;
        ctx.beginPath();
        ctx.arc(headX, weldY, haloRadius, 0, Math.PI * 2);
        ctx.fill();

        ctx.fillStyle = state.isPlaying ? palette.arcCore : palette.ember;
        ctx.beginPath();
        ctx.arc(headX, weldY, 4.4, 0, Math.PI * 2);
        ctx.fill();
        if (!state.isPlaying && state.theme === 'white') {
          ctx.strokeStyle = palette.played;
          ctx.lineWidth = 1.6;
          ctx.stroke();
        }
      }

      if (state.style === 'welding' && (state.isPlaying || sparks.length > 0)) {
        rafId = global.requestAnimationFrame(drawFrame);
      } else {
        rafId = null;
      }
    }

    function schedule() {
      if (rafId !== null) return;
      lastTime = performance.now();
      rafId = global.requestAnimationFrame(drawFrame);
    }

    var ro = null;
    if (typeof global.ResizeObserver === 'function') {
      ro = new global.ResizeObserver(function () {
        resize();
        schedule();
      });
      ro.observe(canvas);
    } else {
      global.addEventListener('resize', resize);
    }

    resize();
    schedule();

    return {
      update: function (next) {
        if (!next) return;
        if (typeof next.progress === 'number') state.progress = next.progress;
        if (typeof next.isPlaying === 'boolean') state.isPlaying = next.isPlaying;
        if (typeof next.theme === 'string') state.theme = next.theme;
        if (typeof next.style === 'string') state.style = next.style;
        if (Array.isArray(next.waveform)) state.waveform = next.waveform;
        schedule();
      },
      destroy: function () {
        if (rafId !== null) global.cancelAnimationFrame(rafId);
        if (ro) ro.disconnect();
        else global.removeEventListener('resize', resize);
      },
    };
  }

  global.JaidiWeldingArc = {
    create: createEngine,
    getThemePalette: getThemePalette,
  };
})(window);
