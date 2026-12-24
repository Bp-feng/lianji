// Free Muscle / Z-Anatomy / BodyParts3D, CC BY-SA 4.0. Geometry packed by tools/pack_anatomy.py.
// One indexed mesh and a palette. No animation loop while the view is idle.
"use strict";
const canvas = document.querySelector("canvas");
let channel;
window.addEventListener("message", event => {
    if (channel || event.data !== "connect" || !event.ports[0]) return;
    channel = event.ports[0];
    const fail = () => channel.postMessage("error");
    canvas.addEventListener("webglcontextlost", fail);
    start().catch(fail);
});

function program(gl) {
    const p = gl.createProgram();
    function attach(type, source) {
        const shader = gl.createShader(type);
        gl.shaderSource(shader, "#version 300 es\n" + source);
        gl.compileShader(shader);
        if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) throw Error(gl.getShaderInfoLog(shader));
        gl.attachShader(p, shader);
        gl.deleteShader(shader);
    }
    attach(gl.VERTEX_SHADER, `
        layout(location=0) in vec3 position;
        layout(location=1) in vec3 normal;
        layout(location=2) in float part;
        uniform vec3 palette[48];
        uniform mat3 rotation;
        uniform vec4 viewport;
        uniform float rectus;
        out vec3 shade;
        flat out float id;
        void main() {
            vec3 pos = rotation * position;
            gl_Position = vec4(pos.xy * viewport.xy + viewport.zw, -pos.z * 0.6, 1.);
            // Show the rectus through its thin overlying sheath in the front view.
            // Depth only, in both colour and picking passes. No vertex displacement.
            if (part == rectus) gl_Position.z -= .010 * max(0., rotation[2].z);
            vec3 n = normalize(rotation * normal);
            float light = max(0., dot(n, vec3(-.41, .5, .76)));
            float fill = max(0., dot(n, vec3(.82, .15, .55)));
            float rim = pow(1. - abs(n.z), 3.);
            vec3 base = palette[int(part)];
            shade = base * (.49 + .54 * light + .24 * fill) + vec3(.065 * rim);
            id = part;
        }
    `);
    attach(gl.FRAGMENT_SHADER, `
        precision highp float;
        in vec3 shade;
        flat in float id;
        uniform int pass;
        out vec4 color;
        void main() {
            if (pass == 1) color = vec4(id / 255., 0., 0., 1.);
            else if (pass == 2) color = vec4(shade * .35 + vec3(.05, .61, .71), 1.);
            else color = vec4(shade, 1.);
        }
    `);
    gl.linkProgram(p);
    if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw Error(gl.getProgramInfoLog(p));
    gl.useProgram(p);
    return name => gl.getUniformLocation(p, name);
}

async function start() {
    const gl = canvas.getContext("webgl2", { antialias: true, alpha: false });
    if (!gl) throw Error("WebGL2 unavailable");
    const location = program(gl);
    const response = await fetch("anatomy.bin", { credentials: "omit" });
    if (!response.ok) throw Error("Missing model");
    const data = await response.arrayBuffer();
    const length = new DataView(data).getUint32(0, true);
    const header = new TextDecoder().decode(new Uint8Array(data, 4, length));
    const { regions, vertexBytes } = JSON.parse(header);
    const keys = Object.keys(regions);
    gl.uniform1f(location("rectus"), keys.indexOf("abs"));
    const indices = new Uint32Array(data, 4 + length + vertexBytes);
    function upload(target, array) {
        gl.bindBuffer(target, gl.createBuffer());
        gl.bufferData(target, array, gl.STATIC_DRAW);
    }
    upload(gl.ARRAY_BUFFER, new Uint8Array(data, 4 + length, vertexBytes));
    upload(gl.ELEMENT_ARRAY_BUFFER, indices);
    gl.vertexAttribPointer(0, 3, gl.SHORT, true, 10, 0);
    gl.vertexAttribPointer(1, 3, gl.BYTE, true, 10, 6);
    gl.vertexAttribPointer(2, 1, gl.UNSIGNED_BYTE, false, 10, 9);
    for (let i = 0; i < 3; i++) gl.enableVertexAttribArray(i);
    gl.enable(gl.DEPTH_TEST);
    gl.disable(gl.DITHER);
    const rot = location("rotation"), view = location("viewport");
    const pass = location("pass"), palette = location("palette[0]");
    const count = indices.length;
    const clamp = (x, lo, hi) => Math.max(lo, Math.min(hi, x));
    let yaw = 0, pitch = 0, zoom = 1, shiftX = 0, shiftY = 0;
    let selected = "", frame = 0, painted = false;
    function draw(range, mode) {
        gl.uniform1i(pass, mode);
        gl.drawElements(gl.TRIANGLES, range[1], gl.UNSIGNED_INT, range[0] * 4);
    }
    function render(pick = false) {
        const c = Math.cos(yaw), s = Math.sin(yaw);
        const a = Math.cos(pitch), b = Math.sin(pitch);
        gl.uniformMatrix3fv(rot, false, [c, s*b, -s*a, 0, a, b, s, -c*b, c*a]);
        const ratio = canvas.height / canvas.width;
        const scale = Math.min(.95, 1.65 / ratio) * zoom;
        gl.uniform4f(view, scale * ratio, scale, shiftX, shiftY);
        gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
        draw([0, count], pick ? 1 : 0);
        // A separate depth pass reveals even the portions under other muscles.
        if (!pick && regions[selected]) {
            gl.clear(gl.DEPTH_BUFFER_BIT);
            draw(regions[selected], 2);
        }
    }
    function invalidate() {
        if (!frame) frame = requestAnimationFrame(() => {
            frame = 0;
            render();
            if (!painted && canvas.clientWidth > 0 && canvas.clientHeight > 0) {
                painted = true;
                channel.postMessage(gl.getError() === gl.NO_ERROR ? "ready" : "error");
            }
        });
    }
    function resize() {
        const density = Math.min(devicePixelRatio, 2.5);
        // Android WebView can resolve percentage heights to zero inside a scrolling
        // Compose layout. Give the canvas an explicit CSS size and a HiDPI buffer.
        canvas.style.width = innerWidth + "px";
        canvas.style.height = innerHeight + "px";
        canvas.width = Math.max(1, Math.round(innerWidth * density));
        canvas.height = Math.max(1, Math.round(innerHeight * density));
        gl.viewport(0, 0, canvas.width, canvas.height);
        if (canvas.clientWidth > 0 && canvas.clientHeight > 0) invalidate();
    }
    // Sample a single pixel without MSAA. Blending two adjacent ids could select
    // a third, unrelated muscle at a boundary.
    const target = gl.createFramebuffer();
    gl.bindFramebuffer(gl.FRAMEBUFFER, target);
    function attachPixel(format, point) {
        const buffer = gl.createRenderbuffer();
        gl.bindRenderbuffer(gl.RENDERBUFFER, buffer);
        gl.renderbufferStorage(gl.RENDERBUFFER, format, 1, 1);
        gl.framebufferRenderbuffer(gl.FRAMEBUFFER, point, gl.RENDERBUFFER, buffer);
    }
    attachPixel(gl.RGBA8, gl.COLOR_ATTACHMENT0);
    attachPixel(gl.DEPTH_COMPONENT16, gl.DEPTH_ATTACHMENT);
    if (gl.checkFramebufferStatus(gl.FRAMEBUFFER) !== gl.FRAMEBUFFER_COMPLETE) throw Error("Picking unavailable");
    gl.bindFramebuffer(gl.FRAMEBUFFER, null);
    function pick(x, y) {
        const px = clamp(Math.floor(x * canvas.width / innerWidth), 0, canvas.width - 1);
        const py = clamp(canvas.height - 1 - Math.floor(y * canvas.height / innerHeight), 0, canvas.height - 1);
        gl.bindFramebuffer(gl.FRAMEBUFFER, target);
        gl.viewport(-px, -py, canvas.width, canvas.height);
        gl.clearColor(0, 0, 0, 1);
        render(true);
        const pixel = new Uint8Array(4);
        gl.readPixels(0, 0, 1, 1, gl.RGBA, gl.UNSIGNED_BYTE, pixel);
        gl.bindFramebuffer(gl.FRAMEBUFFER, null);
        gl.viewport(0, 0, canvas.width, canvas.height);
        gl.clearColor(...background, 1);
        const slug = pixel[0] >= 2 ? keys[pixel[0]] : "";
        selected = slug && slug !== selected ? slug : "";
        channel.postMessage("select:" + selected);
        render();
    }

    let background = [1, 1, 1];
    const rgb = color => [(color >> 16 & 255) / 255, (color >> 8 & 255) / 255, (color & 255) / 255];
    function move(factor, x = 0, y = 0, dx = 0, dy = 0) {
        const next = clamp(zoom * factor, 1, 5);
        const mult = next / zoom;
        zoom = next;
        const bound = zoom - 1;
        shiftX = clamp(x + (shiftX - x) * mult + dx, -bound, bound);
        shiftY = clamp(y + (shiftY - y) * mult + dy, -bound, bound);
    }
    channel.onmessage = event => {
        const msg = JSON.parse(event.data);
        if (msg.colors) {
            background = rgb(msg.bg);
            gl.clearColor(...background, 1);
            gl.uniform3fv(palette, keys.flatMap(key => rgb(msg.colors[key] ?? msg.base)));
            selected = msg.selected;
        }
        if (msg.angle !== undefined) {
            pitch = shiftX = shiftY = 0;
            yaw = msg.angle;
            zoom = 1;
            if (regions[msg.focus]) {
                zoom = Math.min(2.15, Math.max(1.25, 2.55 * innerWidth / innerHeight));
                shiftY = clamp(-regions[msg.focus][2] * zoom * .95, 1 - zoom, zoom - 1);
            }
        }
        if (msg.scale) move(msg.scale);
        invalidate();
    };
    addEventListener("resize", resize);
    resize();

    const points = new Map();
    let down, dragged;
    function pair() {
        const [p, q] = points.values();
        return [(p.x + q.x) / innerWidth - 1, 1 - (p.y + q.y) / innerHeight,
            Math.max(1, Math.hypot(p.x - q.x, p.y - q.y))];
    }
    canvas.onpointerdown = e => {
        canvas.setPointerCapture(e.pointerId);
        points.set(e.pointerId, e);
        down = e;
        dragged = points.size > 1;
    };
    canvas.onpointermove = e => {
        const prev = points.get(e.pointerId);
        if (!prev) return;
        if (points.size === 1) {
            if (!dragged && Math.hypot(e.x - down.x, e.y - down.y) < 5) return;
            dragged = true;
            yaw += (e.x - prev.x) * Math.PI * 2 / innerWidth;
            pitch = clamp(pitch + (e.y - prev.y) * 2 / innerHeight, -1.15, 1.15);
            points.set(e.pointerId, e);
        } else {
            const [x, y, d] = pair();
            points.set(e.pointerId, e);
            const [nx, ny, nd] = pair();
            move(nd / d, x, y, nx - x, ny - y);
        }
        invalidate();
    };
    canvas.onpointercancel = e => points.delete(e.pointerId);
    canvas.onpointerup = e => {
        if (points.delete(e.pointerId) && !dragged) pick(e.x, e.y);
    };
}
