#version 150

// SCP-1861: giysisini çıkaranın gördüğü dünya. Görüntü tutam tutam aşağı akar, dalgalanır, sonunda bulanık suya döner.
uniform sampler2D DiffuseSampler;
uniform float Amount; // 0 sağlam, 1 sıvı
uniform float Clock;  // saniye

in vec2 texCoord;
out vec4 fragColor;

float hash(float n) {
    return fract(sin(n * 127.1) * 43758.5453);
}

float noise(float x) {
    float i = floor(x), f = fract(x);
    return mix(hash(i), hash(i + 1.0), f * f * (3.0 - 2.0 * f));
}

// Bu sütunun ne kadar aktığı: kalın ve ince damlalar, her biri kendi hızında.
float run(float x) {
    float thick = noise(x * 9.0 + 3.7), thin = noise(x * 34.0 + 11.3);
    float start = 0.45 * noise(x * 14.0 + 40.0);
    float k = clamp((Amount - start * 0.6) / (1.0 - start * 0.6), 0.0, 1.0);
    return k * k * (0.10 + 0.55 * thick + 0.22 * thin);
}

void main() {
    vec2 uv = texCoord;
    float a = Amount;
    float wave = a * (0.25 + a);
    uv.x += wave * 0.018 * sin(uv.y * 11.0 + Clock * 2.3) + wave * 0.008 * sin(uv.y * 31.0 - Clock * 4.1);
    uv.y += wave * 0.010 * sin(uv.x * 14.0 + Clock * 1.9);

    float fall = run(uv.x);
    // Üstteki görüntü aşağı süzülür; akan yer uzar ve bulanır.
    vec3 sum = vec3(0.0);
    float total = 0.0;
    for (int i = 0; i < 8; i++) {
        float q = float(i) / 7.0;
        float w = 1.0 - 0.6 * q;
        vec2 p = vec2(uv.x + (noise(uv.y * 20.0 + q * 3.0) - 0.5) * 0.02 * a * a, uv.y + fall * (0.55 + 0.45 * q));
        p.y = p.y > 1.0 ? 2.0 - p.y : p.y;
        float split = 0.006 * a;
        sum += w * vec3(texture(DiffuseSampler, p + vec2(split, 0.0)).r, texture(DiffuseSampler, p).g, texture(DiffuseSampler, p - vec2(split, 0.0)).b);
        total += w;
    }
    vec3 c = sum / total;

    // Damlaların kenarında ışık kırılır.
    float edge = run(uv.x + 0.004) - run(uv.x - 0.004);
    c *= 1.0 + clamp(edge * 9.0, -0.35, 0.45);

    // Etin rengi suya karışır.
    float grey = dot(c, vec3(0.3, 0.55, 0.15));
    vec3 liquid = vec3(0.30, 0.085, 0.07) * (0.5 + 2.2 * grey) + vec3(0.018, 0.004, 0.004);
    c = mix(c, liquid, smoothstep(0.1, 0.95, a) * 0.8);

    // Göz kapanmaz, yalnızca dolar: aşağıdan yükselen koyu sıvı.
    float level = smoothstep(0.62, 1.0, a) * 1.25 - 0.05 + 0.02 * sin(uv.x * 9.0 + Clock * 2.0) + 0.012 * sin(uv.x * 23.0 - Clock * 3.1);
    float below = smoothstep(0.0, 0.02, level - texCoord.y);
    c = mix(c, vec3(0.085, 0.016, 0.014) + liquid * 0.25, below * 0.9);
    c += vec3(0.10, 0.035, 0.03) * smoothstep(0.012, 0.0, abs(level - texCoord.y)) * step(0.63, a);

    vec2 v = texCoord - 0.5;
    c *= 1.0 - a * 0.8 * dot(v, v) * 2.0;
    c *= 1.0 - smoothstep(0.93, 1.0, a);
    fragColor = vec4(c, 1.0);
}
