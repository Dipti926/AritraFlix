// Minimal web environment for Nuvio providers inside QuickJS.
// The Kotlin host only sees __drain(), __resolve(), __start() and __result.
(function (g) {
  'use strict';
  g.global = g.self = g.window = g;

  var queue = [], pending = {}, nextId = 1;
  function send(req, handler) {
    req.id = nextId++;
    pending[req.id] = handler;
    queue.push(req);
    return req.id;
  }
  g.__drain = function () { var out = JSON.stringify(queue); queue = []; return out; };
  g.__resolve = function (id, json) {
    var h = pending[id];
    delete pending[id];
    if (h) h(JSON.parse(json));
  };

  g.console = { log: function () {}, info: function () {}, warn: function () {}, error: function () {}, debug: function () {} };

  g.setTimeout = function (fn, ms) {
    var args = Array.prototype.slice.call(arguments, 2);
    return send({ type: 'timer', ms: Number(ms) || 0 }, function () { if (typeof fn === 'function') fn.apply(null, args); });
  };
  g.clearTimeout = function (id) {
    delete pending[id];
    queue = queue.filter(function (r) { return r.id !== id; });
    queue.push({ type: 'cancel', id: id });
  };
  g.setInterval = function () { return 0; };
  g.clearInterval = function () {};

  // ---- base64 / text ----------------------------------------------------------------------
  var B64 = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';
  function btoa(s) {
    s = String(s);
    var out = '';
    for (var i = 0; i < s.length; i += 3) {
      var a = s.charCodeAt(i), b = s.charCodeAt(i + 1), c = s.charCodeAt(i + 2);
      if (a > 255 || b > 255 || c > 255) throw new Error('btoa: character out of range');
      var n = (a << 16) | ((b || 0) << 8) | (c || 0);
      out += B64[(n >> 18) & 63] + B64[(n >> 12) & 63] +
        (i + 1 < s.length ? B64[(n >> 6) & 63] : '=') + (i + 2 < s.length ? B64[n & 63] : '=');
    }
    return out;
  }
  function atob(s) {
    s = String(s).replace(/[\s=]+/g, '').replace(/-/g, '+').replace(/_/g, '/');
    var out = '', bits = 0, buf = 0;
    for (var i = 0; i < s.length; i++) {
      var v = B64.indexOf(s[i]);
      if (v < 0) throw new Error('atob: invalid base64');
      buf = ((buf << 6) | v) & 0xffffff;
      bits += 6;
      if (bits >= 8) { bits -= 8; out += String.fromCharCode((buf >> bits) & 255); }
    }
    return out;
  }
  g.btoa = btoa;
  g.atob = atob;

  function utf8Binary(s) { return unescape(encodeURIComponent(String(s))); }
  function binaryUtf8(s) { try { return decodeURIComponent(escape(s)); } catch (e) { return s; } }
  function bytesOf(bin) { var u = new Uint8Array(bin.length); for (var i = 0; i < bin.length; i++) u[i] = bin.charCodeAt(i) & 255; return u; }
  function binOf(u) { var s = ''; for (var i = 0; i < u.length; i++) s += String.fromCharCode(u[i]); return s; }

  g.TextEncoder = function () { this.encode = function (s) { return bytesOf(utf8Binary(s || '')); }; };
  g.TextDecoder = function () { this.decode = function (b) { return b ? binaryUtf8(binOf(new Uint8Array(b.buffer || b))) : ''; }; };

  function wrapBytes(bin) {
    var u = bytesOf(bin);
    u.toString = function (enc) {
      var s = binOf(this);
      if (enc === 'base64') return btoa(s);
      if (enc === 'hex') return Array.prototype.map.call(this, function (x) { return (x < 16 ? '0' : '') + x.toString(16); }).join('');
      if (enc === 'binary' || enc === 'latin1' || enc === 'ascii') return s;
      return binaryUtf8(s);
    };
    return u;
  }
  g.Buffer = {
    from: function (data, enc) {
      if (typeof data !== 'string') return wrapBytes(binOf(new Uint8Array(data)));
      if (enc === 'base64') return wrapBytes(atob(data));
      if (enc === 'hex') return wrapBytes((data.match(/../g) || []).map(function (h) { return String.fromCharCode(parseInt(h, 16)); }).join(''));
      if (enc === 'binary' || enc === 'latin1' || enc === 'ascii') return wrapBytes(data);
      return wrapBytes(utf8Binary(data));
    }
  };

  // ---- URL --------------------------------------------------------------------------------
  function enc(s) { return encodeURIComponent(s).replace(/%20/g, '+'); }
  function dec(s) { var t = String(s).replace(/\+/g, ' '); try { return decodeURIComponent(t); } catch (e) { return t; } }

  function URLSearchParams(init) {
    var list = this._list = [];
    if (typeof init === 'string') {
      init.replace(/^\?/, '').split('&').forEach(function (p) {
        if (!p) return;
        var i = p.indexOf('=');
        list.push(i < 0 ? [dec(p), ''] : [dec(p.slice(0, i)), dec(p.slice(i + 1))]);
      });
    } else if (init instanceof URLSearchParams) {
      init._list.forEach(function (e) { list.push(e.slice()); });
    } else if (Array.isArray(init)) {
      init.forEach(function (e) { list.push([String(e[0]), String(e[1])]); });
    } else if (init) {
      Object.keys(init).forEach(function (k) { list.push([k, String(init[k])]); });
    }
    this._onChange = null;
  }
  var SP = URLSearchParams.prototype;
  SP._changed = function () { if (this._onChange) this._onChange(); };
  SP.append = function (k, v) { this._list.push([String(k), String(v)]); this._changed(); };
  SP.delete = function (k) { for (var i = this._list.length - 1; i >= 0; i--) if (this._list[i][0] === k) this._list.splice(i, 1); this._changed(); };
  SP.get = function (k) { var e = this._list.find(function (x) { return x[0] === k; }); return e ? e[1] : null; };
  SP.getAll = function (k) { return this._list.filter(function (x) { return x[0] === k; }).map(function (x) { return x[1]; }); };
  SP.has = function (k) { return this._list.some(function (x) { return x[0] === k; }); };
  SP.set = function (k, v) {
    var i = this._list.findIndex(function (x) { return x[0] === k; });
    if (i < 0) { this.append(k, v); return; }
    this._list[i][1] = String(v);
    for (var j = this._list.length - 1; j > i; j--) if (this._list[j][0] === k) this._list.splice(j, 1);
    this._changed();
  };
  SP.forEach = function (fn) { this._list.forEach(function (e) { fn(e[1], e[0]); }); };
  SP.entries = function () { return this._list.map(function (e) { return e.slice(); })[Symbol.iterator](); };
  SP.keys = function () { return this._list.map(function (e) { return e[0]; })[Symbol.iterator](); };
  SP.values = function () { return this._list.map(function (e) { return e[1]; })[Symbol.iterator](); };
  SP[Symbol.iterator] = SP.entries;
  SP.toString = function () { return this._list.map(function (e) { return enc(e[0]) + '=' + enc(e[1]); }).join('&'); };
  g.URLSearchParams = URLSearchParams;

  var ABS = /^([a-zA-Z][a-zA-Z0-9+.-]*:)\/\/(?:([^\/?#@]*)@)?([^\/?#]*)([^?#]*)(\?[^#]*)?(#.*)?$/;
  function normalizePath(p) {
    var out = [], parts = p.split('/');
    for (var i = 0; i < parts.length; i++) {
      if (parts[i] === '..') { if (out.length > 1) out.pop(); } else if (parts[i] !== '.') out.push(parts[i]);
    }
    var last = parts[parts.length - 1];
    if (last === '.' || last === '..') out.push('');
    return out.join('/') || '/';
  }
  function URL(input, base) {
    var s = String(input).trim(), m = ABS.exec(s);
    if (!m) {
      if (base === undefined) throw new TypeError('Invalid URL: ' + s);
      var b = base instanceof URL ? base : new URL(base);
      if (s.indexOf('//') === 0) s = b.protocol + s;
      else if (s[0] === '/') s = b.origin + s;
      else if (s[0] === '?') s = b.origin + b.pathname + s;
      else if (s[0] === '#' || s === '') s = b.origin + b.pathname + b.search + s;
      else s = b.origin + b.pathname.replace(/[^\/]*$/, '') + s;
      m = ABS.exec(s);
      if (!m) throw new TypeError('Invalid URL: ' + input);
    }
    this.protocol = m[1].toLowerCase();
    var auth = (m[2] || '').split(':');
    this.username = auth[0] || '';
    this.password = auth[1] || '';
    var host = m[3].toLowerCase();
    var pm = /^(.*?)(?::(\d*))?$/.exec(host);
    this.hostname = pm[1];
    this.port = pm[2] && !((this.protocol === 'http:' && pm[2] === '80') || (this.protocol === 'https:' && pm[2] === '443')) ? pm[2] : '';
    this.pathname = encodeURI(normalizePath(m[4] || '/')).replace(/%25/g, '%');
    this.hash = m[6] && m[6] !== '#' ? m[6] : '';
    var self = this;
    this.searchParams = new URLSearchParams(m[5] || '');
    this._search = m[5] && m[5] !== '?' ? m[5].replace(/ /g, '%20') : '';
    this.searchParams._onChange = function () { var q = self.searchParams.toString(); self._search = q ? '?' + q : ''; };
  }
  Object.defineProperties(URL.prototype, {
    host: { get: function () { return this.hostname + (this.port ? ':' + this.port : ''); } },
    origin: { get: function () { return this.protocol + '//' + this.host; } },
    search: {
      get: function () { return this._search; },
      set: function (v) {
        v = String(v).replace(/^\?/, '');
        this._search = v ? '?' + v : '';
        this.searchParams._list = new URLSearchParams(v)._list;
      }
    },
    href: { get: function () { return this.origin + this.pathname + this.search + this.hash; } }
  });
  URL.prototype.toString = URL.prototype.toJSON = function () { return this.href; };
  g.URL = URL;

  // ---- abort ------------------------------------------------------------------------------
  function AbortSignal() { this.aborted = false; this.timeoutMs = 0; this._listeners = []; }
  AbortSignal.prototype.addEventListener = function (type, fn) { if (type === 'abort') this._listeners.push(fn); };
  AbortSignal.prototype.removeEventListener = function (type, fn) { this._listeners = this._listeners.filter(function (x) { return x !== fn; }); };
  AbortSignal.timeout = function (ms) { var s = new AbortSignal(); s.timeoutMs = ms; return s; };
  function AbortController() {
    var signal = this.signal = new AbortSignal();
    this.abort = function () {
      if (signal.aborted) return;
      signal.aborted = true;
      if (signal.onabort) signal.onabort();
      signal._listeners.slice().forEach(function (f) { f(); });
    };
  }
  g.AbortSignal = AbortSignal;
  g.AbortController = AbortController;

  function FormData() { this._list = []; }
  FormData.prototype.append = function (k, v) { this._list.push([String(k), String(v)]); };
  FormData.prototype.set = function (k, v) { this._list = this._list.filter(function (e) { return e[0] !== k; }); this.append(k, v); };
  g.FormData = FormData;

  // ---- fetch ------------------------------------------------------------------------------
  function Headers(map) {
    var h = {};
    Object.keys(map || {}).forEach(function (k) { h[k.toLowerCase()] = String(map[k]); });
    this.get = function (k) { var v = h[String(k).toLowerCase()]; return v === undefined ? null : v; };
    this.has = function (k) { return h[String(k).toLowerCase()] !== undefined; };
    this.set = this.append = function (k, v) { h[String(k).toLowerCase()] = String(v); };
    this.forEach = function (fn) { Object.keys(h).forEach(function (k) { fn(h[k], k); }); };
    this.entries = function () { return Object.keys(h).map(function (k) { return [k, h[k]]; })[Symbol.iterator](); };
    this.keys = function () { return Object.keys(h)[Symbol.iterator](); };
    this.getSetCookie = function () { return h['set-cookie'] ? h['set-cookie'].split('\n') : []; };
    this[Symbol.iterator] = this.entries;
  }
  g.Headers = Headers;

  function makeResponse(r) {
    var res = {
      ok: r.status >= 200 && r.status < 300,
      status: r.status,
      statusText: r.statusText || '',
      url: r.url,
      redirected: !!r.redirected,
      headers: new Headers(r.headers),
      text: function () { return Promise.resolve(r.body); },
      json: function () { return new Promise(function (ok) { ok(JSON.parse(r.body)); }); },
      arrayBuffer: function () { return Promise.resolve(bytesOf(utf8Binary(r.body)).buffer); },
      clone: function () { return makeResponse(r); }
    };
    return res;
  }

  g.fetch = function (input, init) {
    init = init || {};
    return new Promise(function (resolve, reject) {
      var signal = init.signal;
      if (signal && signal.aborted) { reject(new Error('Aborted')); return; }
      var headers = {};
      var src = init.headers || {};
      if (typeof src.forEach === 'function' && !Array.isArray(src)) src.forEach(function (v, k) { headers[k] = String(v); });
      else if (Array.isArray(src)) src.forEach(function (e) { headers[e[0]] = String(e[1]); });
      else Object.keys(src).forEach(function (k) { if (src[k] !== undefined && src[k] !== null) headers[k] = String(src[k]); });

      function contentType(value) {
        if (!Object.keys(headers).some(function (k) { return k.toLowerCase() === 'content-type'; })) headers['Content-Type'] = value;
      }
      var body = init.body;
      if (body instanceof URLSearchParams) {
        contentType('application/x-www-form-urlencoded;charset=UTF-8');
        body = body.toString();
      } else if (body instanceof FormData) {
        var boundary = '----nuvio' + Math.random().toString(16).slice(2);
        contentType('multipart/form-data; boundary=' + boundary);
        body = body._list.map(function (e) {
          return '--' + boundary + '\r\nContent-Disposition: form-data; name="' + e[0] + '"\r\n\r\n' + e[1] + '\r\n';
        }).join('') + '--' + boundary + '--\r\n';
      } else if (body !== undefined && body !== null) {
        contentType('text/plain;charset=UTF-8');
        body = String(body);
      }

      var id = send({
        type: 'fetch',
        url: String(input && input.url ? input.url : input),
        method: String(init.method || 'GET').toUpperCase(),
        headers: headers,
        body: body === undefined ? null : body,
        redirect: init.redirect || 'follow',
        timeoutMs: signal ? signal.timeoutMs : 0
      }, function (r) {
        if (r.error) reject(new TypeError(r.error));
        else resolve(makeResponse(r));
      });
      if (signal) signal.addEventListener('abort', function () {
        g.clearTimeout(id);
        reject(new Error('Aborted'));
      });
    });
  };

  g.require = function (name) {
    var lib = g.__libs && g.__libs[name];
    if (!lib) throw new Error('Module not available: ' + name);
    return lib;
  };

  g.__result = null;
  g.__start = function (argsJson) {
    var a = JSON.parse(argsJson);
    var provider = g.__provider;
    var fn = (provider && provider.getStreams) || g.getStreams;
    new Promise(function (resolve) {
      if (typeof fn !== 'function') throw new Error('Provider has no getStreams()');
      resolve(fn(a.tmdbId, a.mediaType, a.season, a.episode));
    }).then(function (streams) {
      g.__result = JSON.stringify({ streams: Array.isArray(streams) ? streams : [] });
    }).catch(function (e) {
      g.__result = JSON.stringify({ error: String((e && e.message) || e) });
    });
  };
})(globalThis);
