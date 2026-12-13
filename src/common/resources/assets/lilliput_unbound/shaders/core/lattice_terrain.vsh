//#if MC >= 1.21.2
//#if MC >= 26.3
#version 330
#extension GL_ARB_separate_shader_objects : require

// Lilliput Unbound lattice terrain (DESIGN.md 14.2, D61): vanilla's terrain
// vertex shader, except that the section-relative position is in lattice
// cells and is scaled to world blocks before fog and projection.
// ChunkPosition - CameraBlockPos is the section's offset from the camera's
// lattice cell; ChunkVisibility carries the lattice scale (2^k); the
// sub-cell camera offset is in ModelViewMat.

#include <minecraft:fog.glsl>
#include <minecraft:globals.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>
#include <minecraft:terrainglobals.glsl>
#include <minecraft:chunksection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV2;

#ifndef OIT_ALPHA_ONLY
uniform sampler2D Sampler2;
#endif

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 vertexColor;
layout(location = 3) out vec2 texCoord0;
layout(location = 4) out float chunkVisibility;

void main() {
    vec3 pos = (Position + vec3(ChunkPosition - CameraBlockPos)) * ChunkVisibility;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);

    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);
    #ifndef OIT_ALPHA_ONLY
    vertexColor = Color * sample_lightmap(Sampler2, UV2);
    #else
    vertexColor = Color;
    #endif
    texCoord0 = UV0;
    chunkVisibility = 1.0;
}
//#else
//$$ #version 330
//$$
//$$ // Lilliput Unbound lattice terrain before 26.3 (DESIGN.md 14.2, D61, D411):
//$$ // vanilla's terrain vertex shader, except that the section-relative
//$$ // position is in lattice cells. The section's ModelViewMat is the view
//$$ // rotation, the sub-cell camera offset and the lattice scale (2^k); the
//$$ // scale is read back from it so that fog distances are world distances.
//$$ // ChunkVisibility stays 1: vanilla's fragment shader mixes fog by it.
//$$
//$$ #moj_import <minecraft:fog.glsl>
//#if MC >= 1.21.11
//$$ #moj_import <minecraft:globals.glsl>
//$$ #moj_import <minecraft:chunksection.glsl>
//#else
//$$ // 1.21.10 (D419): the section's transform UBO; ModelOffset is the section origin minus the camera's lattice cell
//$$ #moj_import <minecraft:dynamictransforms.glsl>
//#endif
//$$ #moj_import <minecraft:projection.glsl>
//#if MC >= 26.1
//$$ #moj_import <minecraft:sample_lightmap.glsl>
//#endif
//$$
//$$ in vec3 Position;
//$$ in vec4 Color;
//$$ in vec2 UV0;
//$$ in ivec2 UV2;
//$$
//$$ uniform sampler2D Sampler2;
//$$
//$$ out float sphericalVertexDistance;
//$$ out float cylindricalVertexDistance;
//$$ out vec4 vertexColor;
//$$ out vec2 texCoord0;
//$$
//#if MC < 26.1
//$$ // before 26.1 the terrain shader has the lightmap lookup inline (no include)
//$$ vec4 sample_lightmap(sampler2D lightMap, ivec2 uv) {
//$$     return texture(lightMap, clamp((uv / 256.0) + 0.5 / 16.0, vec2(0.5 / 16.0), vec2(15.5 / 16.0)));
//$$ }
//$$
//#endif
//$$ void main() {
//#if MC >= 1.21.11
//$$     vec3 cells = Position + vec3(ChunkPosition - CameraBlockPos);
//#else
//$$     vec3 cells = Position + ModelOffset;
//#endif
//$$     gl_Position = ProjMat * ModelViewMat * vec4(cells, 1.0);
//$$     vec3 pos = cells * length(ModelViewMat[0].xyz);
//$$
//$$     sphericalVertexDistance = fog_spherical_distance(pos);
//$$     cylindricalVertexDistance = fog_cylindrical_distance(pos);
//$$     vertexColor = Color * sample_lightmap(Sampler2, UV2);
//$$     texCoord0 = UV0;
//$$ }
//#endif
//#endif
