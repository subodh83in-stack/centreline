precision mediump float;

uniform sampler2D uSampler;
uniform sampler2D uObject;
uniform float uAlpha;

varying vec2 vTextureCoord;
varying vec2 vTextureObjectCoord;

// Android hands over colours already multiplied by their transparency, so they are added, not mixed again.
void main() {
  vec4 under = texture2D(uSampler, vTextureCoord);
  vec4 over = texture2D(uObject, vTextureObjectCoord);
  gl_FragColor = vec4(under.rgb * (1.0 - over.a * uAlpha) + over.rgb * uAlpha, 1.0);
}
