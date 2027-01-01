package app.centreline;

import com.pedro.encoder.input.gl.render.filters.object.ImageFilterRender;

/** An image over the picture, with see-through parts shown exactly as they were drawn. */
class Layer extends ImageFilterRender {
  Layer(int shader) { fragment = shader; }
}
