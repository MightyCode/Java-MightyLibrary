/**
 * SVG files read into an immutable tree: groups with their ids and transformations, shapes as absolute paths
 * (move, line, quadratic and cubic curves, close) with their computed styles, gradients and clip paths. The tree is
 * shared by every user of a file and readable from any thread; a project may write its own renderer or tool on it.
 */
@API(status = EXPERIMENTAL)
package io.github.mightycode.mightylib.resources.svg;

import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;
