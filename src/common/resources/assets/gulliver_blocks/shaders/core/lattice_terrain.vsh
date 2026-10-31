#version 330
#extension GL_ARB_separate_shader_objects : require

// Gulliver Blocks lattice terrain (DESIGN.md 14.2, D61): vanilla's terrain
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
