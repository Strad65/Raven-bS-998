#version 120

uniform int composite;

void main() {
    gl_Position = composite == 1 ? ftransform() : gl_Vertex;
}
