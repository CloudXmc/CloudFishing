#version 330
#extension GL_ARB_separate_shader_objects : require
#include <minecraft:projection.glsl>
#include <minecraft:dynamictransforms.glsl>
layout(location=0) in vec3 Position;
layout(location=1) in vec4 Color;
layout(location=2) in vec2 UV0;
layout(location=2) out vec4 vertexColor;
layout(location=3) out vec2 texCoord0;

#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
#include <minecraft:fog.glsl>
#include <minecraft:sample_lightmap.glsl>
layout(location=3) in ivec2 UV2;
uniform sampler2D Sampler2;
layout(location=0) out float sphericalVertexDistance;
layout(location=1) out float cylindricalVertexDistance;
#elif defined(IS_GUI) && !defined(IS_GRAYSCALE)
#include <minecraft:globals.glsl>
#endif

void main() {
    vec3 pos = Position;
    texCoord0 = UV0;
    vertexColor = Color;
#if !defined(IS_GUI) && !defined(IS_SEE_THROUGH)
    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);
    vertexColor *= sample_lightmap(Sampler2, UV2);
#elif defined(IS_GUI) && !defined(IS_GRAYSCALE)
    // 只识别教程页指定行上的 8×8 精灵，普通文字保持原版投影。
    ivec3 id = ivec3(round(Color.rgb * 255.0));
    bool fixedPage = id.r == 25 && id.g == 205 && id.b >= 144 && id.b <= 146;
    int code = id.g * 256 + id.b;
    // 第四课的只读练习标题。26.3 的六行容器为 176×222，标题相对左上角 (8,6)。
    // 每层只接受标题位置的 8×8 四角，避免影响聊天、提示和其他插件的同色文字。
    if (id.r == 28 && code < 44000) {
        vec2 size = abs(vec2(2.0 / ProjMat[0][0], 2.0 / ProjMat[1][1]));
        vec2 center = floor(ceil(size - 0.001) * 0.5);
        int layer = code / 4000;
        vec2 delta = pos.xy - (center + vec2(-80.0 + float(layer)*8.0, -106.0));
        if (all(lessThan(abs(abs(delta - 4.0) - 4.0), vec2(1.6)))) {
            vec2 corner = step(vec2(4.0),delta);
            float age = mod(GameTime*24000.0 - float(code % 4000) + 24000.0, 4000.0);
            if (age > 3960.0) age = 0.0;
            float phase = mod(age,80.0);
            float fish = 38.0 - 34.0 * cos(phase * 0.07853981634);
            bool inside = abs(fish - 38.0) <= 14.0;
            float unit = min(min((center.y - 33.0)/360.0, size.x*0.82/992.0),0.70);
            vec2 board = vec2(center.x-round(496.0*unit), center.y-25.0-round(360.0*unit));
            vertexColor = vec4(1.0,1.0,1.0,Color.a);
            if (layer == 0) {
                pos.xy = mix(vec2(-2.0),size+2.0,corner);
            } else if (layer == 1) {
                pos.xy = center + vec2(-88.0,15.0) + corner*vec2(176.0,95.0);
            } else if (layer == 2) {
                pos.xy = board + round(corner*vec2(992.0,360.0)*unit);
            } else if (layer == 3 || layer == 10) {
                pos.xy = board + (vec2(140.0 + 8.0*fish,149.0) + corner*vec2(104.0,64.0))*unit;
                if ((layer == 3) != (phase <= 40.0)) {
                    gl_Position = vec4(-2.0,-2.0,0.0,1.0);
                    return;
                }
            } else if (layer == 4 || layer == 5) {
                pos.xy = center + vec2(-81.0,-22.0) + corner*vec2(162.0,36.0);
                if (layer == 5) vertexColor.a *= inside ? 1.0 : 0.42 + 0.09*cos(age*0.42);
            } else if (layer == 9) {
                pos.xy = board + round((vec2(525.0,17.0)+corner*vec2(215.0,51.0))*unit);
            } else {
                bool show = (layer == 6 && age < 14.0) || (layer == 7 && age >= 14.0 && inside)
                         || (layer == 8 && age >= 14.0 && !inside);
                if (!show) {
                    gl_Position = vec4(-2.0,-2.0,0.0,1.0);
                    return;
                }
                pos.xy = board + round((vec2(0.0,291.0) + corner*vec2(992.0,69.0))*unit);
            }
            gl_Position = ProjMat * ModelViewMat * vec4(pos,1.0);
            return;
        }
    }
    bool guided = id.r == 27 && code < 64800;
    bool timed = (id.r == 26 && code < 60000) || guided;
    if (fixedPage || timed) {
        vec2 size = abs(vec2(2.0 / ProjMat[0][0], 2.0 / ProjMat[1][1]));
        float left = floor(ceil(size.x - 0.001) * 0.5) - 60.0;
        int slot = timed ? code / 2400 : id.b - 144;
        int layer = timed ? 1 + slot % 2 : slot;
        vec2 start = vec2(left + float(slot % 10) * 8.0, timed ? 49.0 + float(slot / 10)*9.0 : 31.0);
        vec2 delta = pos.xy - start;
        if (all(lessThan(abs(abs(delta - 4.0) - 4.0), vec2(1.6)))) {
            vec2 corner = step(vec2(4.0),delta);
            vertexColor = vec4(1.0,1.0,1.0,Color.a);
            float elapsed = mod(GameTime*24000.0 - float(code % 2400)*10.0 + 24000.0,24000.0);
            if (elapsed > 23960.0) elapsed = 0.0;
            int page = min(guided ? 3 : 9,int(elapsed/160.0));
            bool show = !timed || (slot < 20 && slot / 2 == page)
                    || slot == (page == 0 ? 21 : 20) || slot == (page == 9 ? 23 : 22) || slot == 24
                    || (guided && slot == (page == 3 ? 25 : 26));
            if (!show) {
                gl_Position = vec4(-2.0,-2.0,0.0,1.0);
                return;
            }
            if (layer == 0) {
                pos.xy = mix(vec2(-2.0),size+2.0,corner);
            } else if (guided && slot >= 25) {
                pos.xy = vec2(left+44.0,28.0) + corner*vec2(30.0,20.0);
            } else if (timed && slot >= 20 && slot < 24) {
                pos.xy = vec2(left + (slot < 22 ? 7.0 : 81.0),28.0) + corner * vec2(30.0,20.0);
            } else {
                // 夜景铺满屏幕，教程卡片预留顶部按钮空间。与 1.3.1 的手动页保持相同大小。
                const vec2 design = vec2(992.0,512.0);
                float height = min(size.y * 0.65,size.y - 64.0);
                float unit = min(size.x * 0.82 / design.x,height / design.y);
                vec2 base = round((size - round(design * unit)) * 0.5);
                base.y = max(56.0,base.y);
                vec2 p = corner * design;
                if (layer == 2) p.y = 92.0 + corner.y*272.0;
                pos.xy = base + round(p*unit);
                if (timed && slot == 24) {
                    float progress = page == 9 || (guided && page == 3) ? 1.0 : fract(elapsed/160.0);
                    pos.xy = base + vec2(round(corner.x*design.x*unit*progress),
                            round(design.y*unit) + 1.0 + corner.y*max(1.0,round(unit*3.0)));
                }
            }
        }
    }
#endif
    gl_Position = ProjMat * ModelViewMat * vec4(pos,1.0);
}
