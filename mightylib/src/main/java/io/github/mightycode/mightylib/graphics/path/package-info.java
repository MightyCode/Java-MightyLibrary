/**
 * Vector paths in 2D and their geometry: paths of lines, quadratic and cubic curves and arcs ({@link
 * io.github.mightycode.mightylib.graphics.path.VectorPath}), built in code or read from SVG files. Every class of the
 * package works without OpenGL and keeps no shared mutable state: it may run on any thread, the workers included.
 */
@API(status = EXPERIMENTAL)
package io.github.mightycode.mightylib.graphics.path;

import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;
