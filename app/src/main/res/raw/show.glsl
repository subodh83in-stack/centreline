#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif

uniform sampler2D uSampler;
uniform sampler2D uObject;
uniform float uAlpha;
uniform float uLit;     // 1 with the spotlights, 0 without
uniform vec4 uLights;   // the middle of each light
uniform vec2 uEdge;     // where the stats begin and end, so what is outside is a photo
uniform vec4 uFaces;    // top and bottom of the photos, one or two rows
uniform vec3 uFlip;     // the sign in the corner: how open, how tilted, which face

varying vec2 vTextureCoord;
varying vec2 vTextureObjectCoord;

const vec2 SIZE = vec2(1280.0, 720.0);
const vec2 SIGN = vec2(1142.0, 665.5);  // its middle on the picture
const vec2 BACK = vec2(900.0, 665.5);   // where the other face is kept on the image
const vec2 HALF = vec2(106.5, 31.0);

float spot(vec2 p, vec2 at) {
  vec2 d = (p - at) / vec2(165.0, 190.0);
  return exp(-pow(dot(d, d) + 0.0001, 2.4));
}

void main() {
  vec4 under = texture2D(uSampler, vTextureCoord);
  vec2 p = vTextureObjectCoord * SIZE;
  vec4 over = vec4(0.0);
  if (p.y > 600.0) {
    vec2 s = p - SIGN;
    float open = uFlip.x;
    if (open > 0.02) {
      float y = s.y / max(0.02, open - s.y * uFlip.y * 0.0032);
      float x = s.x * (1.0 + y * uFlip.y * 0.0032);
      if (abs(x) < HALF.x && abs(y) < HALF.y) over = texture2D(uObject, (mix(SIGN, BACK, uFlip.z) + vec2(x, y)) / SIZE);
    }
  } else {
    over = texture2D(uObject, vTextureObjectCoord);
    if (over.a > 0.0) {
      vec3 light = min(vec3(1.25), 0.92 * (spot(p, uLights.xy) * vec3(1.0) + spot(p, uLights.zw) * vec3(0.94, 0.965, 0.47)));
      bool outside = p.x < uEdge.x || p.x > uEdge.y;
      bool photo = outside && ((p.y > uFaces.x && p.y < uFaces.y) || (p.y > uFaces.z && p.y < uFaces.w));
      vec3 lit = over.rgb;
      if (photo) {
        vec3 warm = (light.r + light.g + light.b) / 3.0 * vec3(1.0, 0.957, 0.882);
        lit = over.rgb * (0.74 + 0.5 * warm) + 0.055 * warm;
      } else if (!outside) {
        lit = over.rgb + min(light, vec3(1.0)) * 0.33 * pow(max(vec3(0.0), 1.0 - over.rgb), vec3(1.3));
      }
      over.rgb = min(vec3(1.0), mix(over.rgb, lit, uLit)) * over.a / max(over.a, 0.001);
    }
  }
  gl_FragColor = vec4(min(vec3(1.0), under.rgb * (1.0 - over.a * uAlpha) + over.rgb * uAlpha), 1.0);
}
