package com.parasitoantiguo.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.parasitoantiguo.ParasitoAntiguo;
import com.parasitoantiguo.entity.ParasiteEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.joml.Matrix4f;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Direct GLB 2.0 renderer for the original skinned Deep Monstrosity mesh. */
public final class GltfParasiteModel {
    private static final ResourceLocation MODEL_RESOURCE =
            new ResourceLocation(ParasitoAntiguo.MOD_ID, "models/entity/deep_monstrosity.glb");
    private static final ResourceLocation DIFFUSE_TEXTURE =
            new ResourceLocation(ParasitoAntiguo.MOD_ID, "dynamic/deep_monstrosity_diffuse");
    private static final ResourceLocation BIRTH_TEXTURE =
            new ResourceLocation(ParasitoAntiguo.MOD_ID, "dynamic/deep_monstrosity_birth");
    private static GltfParasiteModel INSTANCE;

    private final float[] positions, normals, uvs, weights;
    private final int[] joints, indices, jointNodes;
    private final Node[] nodes;
    private final int meshNode;
    private final Matrix4f[] inverseBind;
    private final Map<String, Animation> animations;
    private final ResourceLocation diffuseTexture = DIFFUSE_TEXTURE;
    private final ResourceLocation birthTexture = BIRTH_TEXTURE;
    private final int[] birthVertexColors;
    private final float centerX, centerZ, minY;
    private final float[] skinnedPositions, skinnedNormals;

    public static synchronized GltfParasiteModel get() {
        if (INSTANCE == null) INSTANCE = load();
        return INSTANCE;
    }

    private GltfParasiteModel(byte[] glb) throws Exception {
        ByteBuffer file = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN);
        if (file.getInt(0) != 0x46546C67 || file.getInt(4) != 2) {
            throw new IOException("El recurso no es un GLB 2.0 válido.");
        }
        int cursor = 12;
        byte[] jsonBytes = null;
        byte[] binary = null;
        while (cursor + 8 <= glb.length) {
            int length = file.getInt(cursor);
            int type = file.getInt(cursor + 4);
            cursor += 8;
            if (length < 0 || cursor + length > glb.length) throw new IOException("Chunk GLB fuera de rango.");
            byte[] chunk = new byte[length];
            System.arraycopy(glb, cursor, chunk, 0, length);
            cursor += length;
            if (type == 0x4E4F534A) jsonBytes = chunk;
            else if (type == 0x004E4942) binary = chunk;
        }
        if (jsonBytes == null || binary == null) throw new IOException("El GLB no contiene JSON y BIN.");
        JsonObject root = JsonParser.parseString(new String(jsonBytes, StandardCharsets.UTF_8).trim()).getAsJsonObject();
        JsonArray views = root.getAsJsonArray("bufferViews");
        JsonArray accessors = root.getAsJsonArray("accessors");

        JsonObject primitive = root.getAsJsonArray("meshes").get(0).getAsJsonObject()
                .getAsJsonArray("primitives").get(0).getAsJsonObject();
        JsonObject attributes = primitive.getAsJsonObject("attributes");
        positions = readFloats(binary, views, accessors, attributes.get("POSITION").getAsInt());
        normals = readFloats(binary, views, accessors, attributes.get("NORMAL").getAsInt());
        uvs = readFloats(binary, views, accessors, attributes.get("TEXCOORD_0").getAsInt());
        joints = readInts(binary, views, accessors, attributes.get("JOINTS_0").getAsInt());
        weights = readFloats(binary, views, accessors, attributes.get("WEIGHTS_0").getAsInt());
        indices = readInts(binary, views, accessors, primitive.get("indices").getAsInt());

        JsonArray nodeArray = root.getAsJsonArray("nodes");
        nodes = new Node[nodeArray.size()];
        for (int i = 0; i < nodeArray.size(); i++) nodes[i] = new Node(nodeArray.get(i).getAsJsonObject());
        for (int i = 0; i < nodes.length; i++) {
            JsonArray children = nodeArray.get(i).getAsJsonObject().getAsJsonArray("children");
            if (children != null) for (JsonElement child : children) nodes[child.getAsInt()].parent = i;
        }
        int foundMeshNode = -1;
        for (int i = 0; i < nodes.length; i++) {
            JsonObject node = nodeArray.get(i).getAsJsonObject();
            if (node.has("mesh") && node.get("mesh").getAsInt() == 0) { foundMeshNode = i; break; }
        }
        if (foundMeshNode < 0) throw new IOException("No se encontró el nodo de la malla GLB.");
        meshNode = foundMeshNode;

        JsonObject skin = root.getAsJsonArray("skins").get(0).getAsJsonObject();
        JsonArray jointsJson = skin.getAsJsonArray("joints");
        jointNodes = new int[jointsJson.size()];
        for (int i = 0; i < jointNodes.length; i++) jointNodes[i] = jointsJson.get(i).getAsInt();
        float[] bindData = readFloats(binary, views, accessors, skin.get("inverseBindMatrices").getAsInt());
        inverseBind = new Matrix4f[jointNodes.length];
        for (int i = 0; i < inverseBind.length; i++) {
            float[] matrix = new float[16];
            System.arraycopy(bindData, i * 16, matrix, 0, 16);
            inverseBind[i] = new Matrix4f().set(matrix);
        }

        animations = new HashMap<>();
        for (JsonElement element : root.getAsJsonArray("animations")) {
            JsonObject animationJson = element.getAsJsonObject();
            String name = animationJson.has("name") ? animationJson.get("name").getAsString() : "animation_" + animations.size();
            JsonArray samplers = animationJson.getAsJsonArray("samplers");
            List<Track> tracks = new ArrayList<>();
            float startTime = Float.POSITIVE_INFINITY;
            float endTime = Float.NEGATIVE_INFINITY;
            for (JsonElement channelElement : animationJson.getAsJsonArray("channels")) {
                JsonObject channel = channelElement.getAsJsonObject();
                JsonObject sampler = samplers.get(channel.get("sampler").getAsInt()).getAsJsonObject();
                JsonObject target = channel.getAsJsonObject("target");
                int nodeIndex = target.get("node").getAsInt();
                String path = target.get("path").getAsString();
                float[] times = readFloats(binary, views, accessors, sampler.get("input").getAsInt());
                float[] values = readFloats(binary, views, accessors, sampler.get("output").getAsInt());
                if (times.length > 0) {
                    startTime = Math.min(startTime, times[0]);
                    endTime = Math.max(endTime, times[times.length - 1]);
                }
                tracks.add(new Track(nodeIndex, path, times, values));
            }
            // This GLB stores clips consecutively on one exported timeline. Rebase each clip to t=0.
            if (Float.isFinite(startTime)) {
                for (Track track : tracks) {
                    for (int key = 0; key < track.times.length; key++) track.times[key] -= startTime;
                }
            }
            float duration = Float.isFinite(startTime) ? Math.max(0.0F, endTime - startTime) : 0.0F;
            animations.put(name, new Animation(name, duration, tracks));
        }

        // Resolve the diffuse texture from the material rather than assuming image order.
        JsonObject material = root.getAsJsonArray("materials").get(0).getAsJsonObject();
        JsonObject specGloss = material.getAsJsonObject("extensions")
                .getAsJsonObject("KHR_materials_pbrSpecularGlossiness");
        int diffuseTextureIndex = specGloss.getAsJsonObject("diffuseTexture").get("index").getAsInt();
        int diffuseImageIndex = root.getAsJsonArray("textures").get(diffuseTextureIndex)
                .getAsJsonObject().get("source").getAsInt();
        JsonObject diffuseImage = root.getAsJsonArray("images").get(diffuseImageIndex).getAsJsonObject();
        JsonObject imageView = views.get(diffuseImage.get("bufferView").getAsInt()).getAsJsonObject();
        int imageOffset = imageView.has("byteOffset") ? imageView.get("byteOffset").getAsInt() : 0;
        int imageLength = imageView.get("byteLength").getAsInt();
        byte[] diffusePng = new byte[imageLength];
        System.arraycopy(binary, imageOffset, diffusePng, 0, imageLength);

        NativeImage diffuse = NativeImage.read(new ByteArrayInputStream(diffusePng));
        Minecraft.getInstance().getTextureManager().register(DIFFUSE_TEXTURE, new DynamicTexture(diffuse));
        NativeImage birth = NativeImage.read(new ByteArrayInputStream(diffusePng));
        applyNewbornBonePallor(birth);
        Minecraft.getInstance().getTextureManager().register(BIRTH_TEXTURE, new DynamicTexture(birth));
        birthVertexColors = buildBirthVertexColors();

        skinnedPositions = new float[positions.length];
        skinnedNormals = new float[normals.length];
        skinVertices(buildPalette(null, 0.0F), skinnedPositions, skinnedNormals);
        float loX = Float.POSITIVE_INFINITY, hiX = Float.NEGATIVE_INFINITY;
        float loY = Float.POSITIVE_INFINITY, loZ = Float.POSITIVE_INFINITY, hiZ = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < skinnedPositions.length; i += 3) {
            loX = Math.min(loX, skinnedPositions[i]);
            hiX = Math.max(hiX, skinnedPositions[i]);
            loY = Math.min(loY, skinnedPositions[i + 1]);
            loZ = Math.min(loZ, skinnedPositions[i + 2]);
            hiZ = Math.max(hiZ, skinnedPositions[i + 2]);
        }
        centerX = (loX + hiX) * 0.5F;
        centerZ = (loZ + hiZ) * 0.5F;
        minY = loY;
        ParasitoAntiguo.LOGGER.info("GLB Deep Monstrosity cargado: {} vértices, {} triángulos, {} huesos y {} animaciones.",
                positions.length / 3, indices.length / 3, jointNodes.length, animations.size());
    }

    private static GltfParasiteModel load() {
        try {
            Resource resource = Minecraft.getInstance().getResourceManager().getResource(MODEL_RESOURCE)
                    .orElseThrow(() -> new IOException("No se encontró " + MODEL_RESOURCE));
            try (InputStream input = resource.open()) {
                return new GltfParasiteModel(input.readAllBytes());
            }
        } catch (Exception error) {
            ParasitoAntiguo.LOGGER.error("No se pudo cargar el modelo GLB original de Parásito Antiguo.", error);
            throw new IllegalStateException("No se pudo cargar el modelo 3D Deep Monstrosity.", error);
        }
    }

    private static float[] readFloats(byte[] binary, JsonArray views, JsonArray accessors, int accessorIndex) throws IOException {
        JsonObject accessor = accessors.get(accessorIndex).getAsJsonObject();
        JsonObject view = views.get(accessor.get("bufferView").getAsInt()).getAsJsonObject();
        int count = accessor.get("count").getAsInt();
        int components = componentCount(accessor.get("type").getAsString());
        int componentType = accessor.get("componentType").getAsInt();
        int componentBytes = componentBytes(componentType);
        int stride = view.has("byteStride") ? view.get("byteStride").getAsInt() : components * componentBytes;
        int offset = (view.has("byteOffset") ? view.get("byteOffset").getAsInt() : 0)
                + (accessor.has("byteOffset") ? accessor.get("byteOffset").getAsInt() : 0);
        ByteBuffer data = ByteBuffer.wrap(binary).order(ByteOrder.LITTLE_ENDIAN);
        float[] values = new float[count * components];
        for (int i = 0; i < count; i++) for (int c = 0; c < components; c++) {
            int at = offset + i * stride + c * componentBytes;
            values[i * components + c] = switch (componentType) {
                case 5126 -> data.getFloat(at);
                case 5123 -> Short.toUnsignedInt(data.getShort(at));
                case 5125 -> (float)Integer.toUnsignedLong(data.getInt(at));
                case 5121 -> Byte.toUnsignedInt(data.get(at));
                default -> throw new IOException("Tipo de componente GLB no soportado: " + componentType);
            };
        }
        return values;
    }

    private static int[] readInts(byte[] binary, JsonArray views, JsonArray accessors, int accessorIndex) throws IOException {
        JsonObject accessor = accessors.get(accessorIndex).getAsJsonObject();
        JsonObject view = views.get(accessor.get("bufferView").getAsInt()).getAsJsonObject();
        int count = accessor.get("count").getAsInt();
        int components = componentCount(accessor.get("type").getAsString());
        int componentType = accessor.get("componentType").getAsInt();
        int componentBytes = componentBytes(componentType);
        int stride = view.has("byteStride") ? view.get("byteStride").getAsInt() : components * componentBytes;
        int offset = (view.has("byteOffset") ? view.get("byteOffset").getAsInt() : 0)
                + (accessor.has("byteOffset") ? accessor.get("byteOffset").getAsInt() : 0);
        ByteBuffer data = ByteBuffer.wrap(binary).order(ByteOrder.LITTLE_ENDIAN);
        int[] values = new int[count * components];
        for (int i = 0; i < count; i++) for (int c = 0; c < components; c++) {
            int at = offset + i * stride + c * componentBytes;
            values[i * components + c] = switch (componentType) {
                case 5125 -> data.getInt(at);
                case 5123 -> Short.toUnsignedInt(data.getShort(at));
                case 5121 -> Byte.toUnsignedInt(data.get(at));
                default -> throw new IOException("Índice/hueso GLB con tipo no soportado: " + componentType);
            };
        }
        return values;
    }

    private static int componentCount(String type) throws IOException {
        return switch (type) {
            case "SCALAR" -> 1;
            case "VEC2" -> 2;
            case "VEC3" -> 3;
            case "VEC4" -> 4;
            case "MAT4" -> 16;
            default -> throw new IOException("Tipo de accessor GLB no soportado: " + type);
        };
    }

    private static int componentBytes(int type) throws IOException {
        return switch (type) {
            case 5121 -> 1;
            case 5123 -> 2;
            case 5125, 5126 -> 4;
            default -> throw new IOException("Componente GLB no soportado: " + type);
        };
    }

    private Matrix4f[] buildPalette(Animation animation, float seconds) {
        float[][] translations = new float[nodes.length][];
        float[][] rotations = new float[nodes.length][];
        float[][] scales = new float[nodes.length][];
        boolean[] changed = new boolean[nodes.length];
        for (int i = 0; i < nodes.length; i++) {
            translations[i] = nodes[i].translation.clone();
            rotations[i] = nodes[i].rotation.clone();
            scales[i] = nodes[i].scale.clone();
        }
        if (animation != null) for (Track track : animation.tracks) {
            float[] value = track.sample(seconds);
            if (value == null) continue;
            changed[track.node] = true;
            if ("translation".equals(track.path)) translations[track.node] = value;
            else if ("rotation".equals(track.path)) rotations[track.node] = value;
            else if ("scale".equals(track.path)) scales[track.node] = value;
        }

        Matrix4f[] world = new Matrix4f[nodes.length];
        for (int i = 0; i < nodes.length; i++) {
            Node node = nodes[i];
            Matrix4f local;
            if (node.matrix != null && !changed[i]) {
                local = new Matrix4f().set(node.matrix);
            } else {
                float[] t = translations[i], r = rotations[i], s = scales[i];
                local = new Matrix4f().translation(t[0], t[1], t[2])
                        .rotate(new Quaternionf(r[0], r[1], r[2], r[3]))
                        .scale(s[0], s[1], s[2]);
            }
            world[i] = node.parent < 0 ? local : new Matrix4f(world[node.parent]).mul(local);
        }
        Matrix4f inverseMesh = new Matrix4f(world[meshNode]).invert();
        Matrix4f[] palette = new Matrix4f[jointNodes.length];
        for (int i = 0; i < palette.length; i++) {
            palette[i] = new Matrix4f(inverseMesh).mul(world[jointNodes[i]]).mul(inverseBind[i]);
        }
        return palette;
    }

    private void skinVertices(Matrix4f[] palette, float[] outPositions, float[] outNormals) {
        for (int vertex = 0; vertex < positions.length / 3; vertex++) {
            int p = vertex * 3, j = vertex * 4;
            float x = positions[p], y = positions[p + 1], z = positions[p + 2];
            float nx = normals[p], ny = normals[p + 1], nz = normals[p + 2];
            float ox = 0, oy = 0, oz = 0, onx = 0, ony = 0, onz = 0, total = 0;
            for (int k = 0; k < 4; k++) {
                float weight = weights[j + k];
                int joint = joints[j + k];
                if (weight <= 0.00001F || joint < 0 || joint >= palette.length) continue;
                Matrix4f m = palette[joint];
                float tx = m.m00() * x + m.m10() * y + m.m20() * z + m.m30();
                float ty = m.m01() * x + m.m11() * y + m.m21() * z + m.m31();
                float tz = m.m02() * x + m.m12() * y + m.m22() * z + m.m32();
                float tnx = m.m00() * nx + m.m10() * ny + m.m20() * nz;
                float tny = m.m01() * nx + m.m11() * ny + m.m21() * nz;
                float tnz = m.m02() * nx + m.m12() * ny + m.m22() * nz;
                ox += tx * weight; oy += ty * weight; oz += tz * weight;
                onx += tnx * weight; ony += tny * weight; onz += tnz * weight;
                total += weight;
            }
            if (total < 0.00001F) { ox = x; oy = y; oz = z; onx = nx; ony = ny; onz = nz; }
            float normalLength = (float)Math.sqrt(onx * onx + ony * ony + onz * onz);
            if (normalLength > 0.00001F) { onx /= normalLength; ony /= normalLength; onz /= normalLength; }
            outPositions[p] = ox; outPositions[p + 1] = oy; outPositions[p + 2] = oz;
            outNormals[p] = onx; outNormals[p + 1] = ony; outNormals[p + 2] = onz;
        }
    }

    public void render(ParasiteEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       net.minecraft.client.renderer.MultiBufferSource buffers, int packedLight) {
        Animation animation = animations.get(entity.getModelAnimation());
        if (animation == null) animation = animations.get("idle_normal_1");
        float elapsedTicks = Math.max(0.0F, entity.tickCount - entity.getAnimationStartTick() + partialTick);
        float seconds = elapsedTicks / 20.0F;
        if (animation != null && animation.duration > 0.0F) {
            if (isLooping(animation.name)) seconds %= animation.duration;
            else seconds = Math.min(seconds, animation.duration);
        }

        skinVertices(buildPalette(animation, seconds), skinnedPositions, skinnedNormals);
        poseStack.pushPose();
        // The GLB rig's head faces local +Z (the tail faces -Z). Minecraft yaw zero also faces +Z.
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-entityYaw));
        float modelScale = 0.01F * entity.getGrowthScale();
        poseStack.scale(modelScale, modelScale, modelScale);
        if (entity.isInWater()) {
            // Keep the body visibly half-submerged instead of hovering on top of the water surface.
            poseStack.translate(0.0F, -122.0F, 0.0F);
        }

        float colorProgress = entity.getColorProgress();
        if (colorProgress >= 0.999F) {
            renderPass(poseStack, buffers, packedLight, diffuseTexture, 255, false);
        } else {
            // Preserve the source UV detail from frame one: an ivory-tinted version is the opaque base.
            renderPass(poseStack, buffers, packedLight, birthTexture, 255, true);
            int originalAlpha = Math.round(colorProgress * 255.0F);
            if (originalAlpha > 0) {
                renderPass(poseStack, buffers, packedLight, diffuseTexture, originalAlpha, false);
            }
        }
        poseStack.popPose();
    }

    private void renderPass(PoseStack poseStack, net.minecraft.client.renderer.MultiBufferSource buffers,
                            int packedLight, ResourceLocation texture, int alpha, boolean newbornTint) {
        RenderType renderType = alpha >= 255 && !newbornTint
                ? RenderType.entityCutoutNoCull(texture)
                : newbornTint ? RenderType.entityCutoutNoCull(texture) : RenderType.entityTranslucent(texture);
        VertexConsumer consumer = buffers.getBuffer(renderType);
        var pose = poseStack.last();
        Matrix4f matrix = pose.pose();
        Matrix3f normalMatrix = pose.normal();
        // Minecraft's entity RenderType consumes QUADS, while this GLB primitive is TRIANGLES.
        // Emit each triangle as a degenerate quad (a,b,c,c) so it remains an exact triangle.
        for (int triangle = 0; triangle + 2 < indices.length; triangle += 3) {
            emitVertex(consumer, matrix, normalMatrix, indices[triangle], packedLight, alpha, newbornTint);
            emitVertex(consumer, matrix, normalMatrix, indices[triangle + 1], packedLight, alpha, newbornTint);
            emitVertex(consumer, matrix, normalMatrix, indices[triangle + 2], packedLight, alpha, newbornTint);
            emitVertex(consumer, matrix, normalMatrix, indices[triangle + 2], packedLight, alpha, newbornTint);
        }
    }

    private void emitVertex(VertexConsumer consumer, Matrix4f matrix, Matrix3f normalMatrix,
                            int vertex, int packedLight, int alpha, boolean newbornTint) {
        int p = vertex * 3, uv = vertex * 2;
        int tint = newbornTint ? birthVertexColors[vertex] : 0xFFFFFF;
        consumer.vertex(matrix,
                        skinnedPositions[p] - centerX,
                        skinnedPositions[p + 1] - minY,
                        skinnedPositions[p + 2] - centerZ)
                .color((tint >> 16) & 255, (tint >> 8) & 255, tint & 255, alpha)
                // The source GLB explicitly uses GL_REPEAT in both axes. Native entity textures clamp,
                // so wrap UVs here to preserve the original atlas layout.
                .uv(wrapUv(uvs[uv]), wrapUv(1.0F - uvs[uv + 1]))
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(packedLight)
                .normal(normalMatrix, skinnedNormals[p], skinnedNormals[p + 1], skinnedNormals[p + 2])
                .endVertex();
    }

    /**
     * Re-colors the original albedo toward textured ivory. Luminance and local
     * contrast are retained so skin folds, plates and markings remain visible.
     */
    private static void applyNewbornBonePallor(NativeImage image) {
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int rgba = image.getPixelRGBA(x, y);
                int red = rgba & 255;
                int green = (rgba >>> 8) & 255;
                int blue = (rgba >>> 16) & 255;
                int alpha = (rgba >>> 24) & 255;
                float luminance = (0.2126F * red + 0.7152F * green + 0.0722F * blue) / 255.0F;
                float shade = 0.60F + 0.40F * luminance;
                float paleRed = 226.0F * shade + red * 0.06F;
                float paleGreen = 222.0F * shade + green * 0.06F;
                float paleBlue = 207.0F * shade + blue * 0.08F;
                int outR = Math.min(255, Math.round(paleRed));
                int outG = Math.min(255, Math.round(paleGreen));
                int outB = Math.min(255, Math.round(paleBlue));
                image.setPixelRGBA(x, y, (alpha << 24) | (outB << 16) | (outG << 8) | outR);
            }
        }
    }

    /**
     * Bone-gray articulation accents and a warmer skull/neck tone are weighted
     * from the source rig, not painted onto unrelated UV islands.
     */
    private int[] buildBirthVertexColors() {
        int[] colors = new int[positions.length / 3];
        for (int vertex = 0; vertex < colors.length; vertex++) {
            float headWeight = 0.0F;
            float jointWeight = 0.0F;
            int offset = vertex * 4;
            for (int influence = 0; influence < 4; influence++) {
                float weight = weights[offset + influence];
                int jointIndex = joints[offset + influence];
                if (weight <= 0.0001F || jointIndex < 0 || jointIndex >= jointNodes.length) continue;
                String bone = nodes[jointNodes[jointIndex]].name.toLowerCase(java.util.Locale.ROOT);
                if (bone.contains("head") || bone.contains("neck") || bone.contains("mouse")) {
                    headWeight += weight;
                }
                if (bone.contains("hand") || bone.contains("forearm") || bone.contains("calf")
                        || bone.contains("foot") || bone.contains("lega") || bone.contains("legb")
                        || bone.contains("clavicle")) {
                    jointWeight += weight;
                }
            }
            headWeight = Math.min(1.0F, headWeight);
            jointWeight = Math.min(1.0F, jointWeight);
            float r = 1.0F - 0.10F * headWeight - 0.24F * jointWeight;
            float g = 1.0F - 0.14F * headWeight - 0.20F * jointWeight;
            float b = 1.0F - 0.22F * headWeight - 0.18F * jointWeight;
            colors[vertex] = (Math.round(r * 255.0F) << 16)
                    | (Math.round(g * 255.0F) << 8)
                    | Math.round(b * 255.0F);
        }
        return colors;
    }

    private static float wrapUv(float value) {
        return value - (float) Math.floor(value);
    }

    private static boolean isLooping(String name) {
        return "idle_normal_1".equals(name) || "idle_battle_1".equals(name)
                || "walk_normal_1".equals(name) || "run_battle_1".equals(name)
                || "att_battle_2_loop".equals(name) || "att_battle_4_loop".equals(name)
                || "dead_1_loop".equals(name) || "dmg_critical_loop_1".equals(name);
    }

    private static final class Node {
        int parent = -1;
        final String name;
        final float[] translation = new float[]{0, 0, 0};
        final float[] rotation = new float[]{0, 0, 0, 1};
        final float[] scale = new float[]{1, 1, 1};
        final float[] matrix;

        Node(JsonObject json) {
            name = json.has("name") ? json.get("name").getAsString() : "node";
            copy(json.getAsJsonArray("translation"), translation);
            copy(json.getAsJsonArray("rotation"), rotation);
            copy(json.getAsJsonArray("scale"), scale);
            if (json.has("matrix")) {
                JsonArray values = json.getAsJsonArray("matrix");
                matrix = new float[16];
                for (int i = 0; i < 16; i++) matrix[i] = values.get(i).getAsFloat();
            } else matrix = null;
        }

        private static void copy(JsonArray from, float[] to) {
            if (from != null) for (int i = 0; i < to.length; i++) to[i] = from.get(i).getAsFloat();
        }
    }

    private static final class Animation {
        final String name;
        final float duration;
        final List<Track> tracks;
        Animation(String name, float duration, List<Track> tracks) {
            this.name = name; this.duration = duration; this.tracks = tracks;
        }
    }

    private static final class Track {
        final int node;
        final String path;
        final float[] times, values;
        final int components;
        Track(int node, String path, float[] times, float[] values) {
            this.node = node; this.path = path; this.times = times; this.values = values;
            this.components = "rotation".equals(path) ? 4 : 3;
        }

        float[] sample(float time) {
            if (times.length == 0) return null;
            if (times.length == 1 || time <= times[0]) return slice(0);
            int last = times.length - 1;
            if (time >= times[last]) return slice(last);
            int low = 0, high = last;
            while (high - low > 1) {
                int mid = (low + high) >>> 1;
                if (times[mid] <= time) low = mid; else high = mid;
            }
            float span = times[high] - times[low];
            float alpha = span <= 0.000001F ? 0.0F : (time - times[low]) / span;
            float[] a = slice(low), b = slice(high);
            if ("rotation".equals(path)) {
                Quaternionf qa = new Quaternionf(a[0], a[1], a[2], a[3]);
                Quaternionf qb = new Quaternionf(b[0], b[1], b[2], b[3]);
                qa.slerp(qb, alpha);
                return new float[]{qa.x, qa.y, qa.z, qa.w};
            }
            for (int i = 0; i < components; i++) a[i] += (b[i] - a[i]) * alpha;
            return a;
        }

        private float[] slice(int key) {
            float[] result = new float[components];
            System.arraycopy(values, key * components, result, 0, components);
            return result;
        }
    }
}