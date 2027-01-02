#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif

uniform sampler2D uSampler;
uniform sampler2D uObject;
uniform float uAlpha;
uniform vec4 uPlace;   // the middle, then half the width and height of the dot
uniform float uAge;    // 0 when it lands, 1 when it is gone
uniform vec3 uColor;

varying vec2 vTextureCoord;
varying vec2 vTextureObjectCoord;

const vec2 SIZE = vec2(1280.0, 720.0);

float ring(float d, float start) {
  float t = clamp((uAge - start) / 0.72, 0.0, 1.0);
  float out1 = 1.0 - (1.0 - t) * (1.0 - t);
  float size = mix(0.9, 3.6, out1);
  return step(start, uAge) * (1.0 - t) * (1.0 - smoothstep(0.13, 0.34, abs(d - size)));
}

void main() {
  vec4 under = texture2D(uSampler, vTextureCoord);
  vec3 color = under.rgb;
  if (uAge >= 0.0 && uAge < 1.0) {
    vec2 q = (vTextureObjectCoord * SIZE - uPlace.xy) / uPlace.zw;
    float d = length(q);
    if (d < 4.2) {
      float pop = uAge < 0.1 ? mix(0.2, 1.35, uAge / 0.1) : mix(1.35, 1.0, smoothstep(0.1, 0.24, uAge));
      float fade = 1.0 - smoothstep(0.5, 1.0, uAge);
      float dot1 = (1.0 - smoothstep(pop * 0.78, pop, d)) * fade;
      float glow = 0.45 * exp(-d * d / (pop * pop * 1.6)) * fade;
      float rings = max(ring(d, 0.05), 0.6 * ring(d, 0.2));
      color = mix(color, uColor, clamp(max(max(dot1, glow), rings), 0.0, 1.0));
      color = mix(color, vec3(1.0), 0.75 * (1.0 - smoothstep(0.1, 0.5, d / pop)) * (1.0 - smoothstep(0.05, 0.3, uAge)));
    }
  }
  gl_FragColor = vec4(color + 0.0 * uAlpha * texture2D(uObject, vTextureObjectCoord).rgb, 1.0);
}
