#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif

uniform sampler2D uSampler;
uniform sampler2D uObject;
uniform float uAlpha;

varying vec2 vTextureCoord;
varying vec2 vTextureObjectCoord;

vec3 near(vec2 d) { return texture2D(uSampler, vTextureCoord + d * vec2(1.0 / 1280.0, 1.0 / 720.0)).rgb; }

// Before the match the court behind the players is out of focus and darker. When the players are gone, the picture is left alone.
void main() {
  vec3 court = texture2D(uSampler, vTextureCoord).rgb;
  if (uAlpha <= 0.0) { gl_FragColor = vec4(court, 1.0); return; }
  vec3 soft = court * 0.10;
  soft += (near(vec2(3.0, 1.2)) + near(vec2(-3.0, -1.2)) + near(vec2(-1.2, 3.0)) + near(vec2(1.2, -3.0))) * 0.09;
  soft += (near(vec2(4.6, 4.6)) + near(vec2(-4.6, 4.6)) + near(vec2(4.6, -4.6)) + near(vec2(-4.6, -4.6))) * 0.0675;
  soft += (near(vec2(9.5, 0.0)) + near(vec2(-9.5, 0.0)) + near(vec2(0.0, 9.5)) + near(vec2(0.0, -9.5))) * 0.0675;
  vec3 under = mix(court, soft * 0.55, uAlpha);
  vec4 over = texture2D(uObject, vTextureObjectCoord);
  gl_FragColor = vec4(min(vec3(1.0), under * (1.0 - over.a * uAlpha) + over.rgb * uAlpha), 1.0);
}
