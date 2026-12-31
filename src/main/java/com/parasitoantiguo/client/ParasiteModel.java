package com.parasitoantiguo.client;

import com.parasitoantiguo.entity.ParasiteEntity;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

public class ParasiteModel extends HierarchicalModel<ParasiteEntity> {
    private final ModelPart root;
    private final ModelPart body;
    private final ModelPart head;
    private final ModelPart[] legs = new ModelPart[6];
    private final ModelPart[] tendrils = new ModelPart[4];

    public ParasiteModel(ModelPart root) {
        this.root = root;
        this.body = root.getChild("body");
        this.head = body.getChild("head");
        for (int i = 0; i < 6; i++) legs[i] = body.getChild("leg" + i);
        for (int i = 0; i < 4; i++) tendrils[i] = body.getChild("tendril" + i);
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-5.0F, -4.0F, -3.0F, 10.0F, 8.0F, 7.0F), PartPose.offset(0.0F, 16.0F, 0.0F));
        body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 16).addBox(-3.0F, -3.0F, -5.0F, 6.0F, 6.0F, 5.0F), PartPose.offset(0.0F, -1.0F, -3.0F));
        for (int i = 0; i < 6; i++) {
            float x = i % 2 == 0 ? -4.0F : 3.0F;
            float z = -3.0F + (i / 2) * 3.0F;
            body.addOrReplaceChild("leg" + i, CubeListBuilder.create().texOffs(24, 16).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 7.0F, 2.0F), PartPose.offset(x, 1.0F, z));
        }
        for (int i = 0; i < 4; i++) {
            float x = i % 2 == 0 ? -3.0F : 2.0F;
            float z = i < 2 ? -5.0F : 4.0F;
            body.addOrReplaceChild("tendril" + i, CubeListBuilder.create().texOffs(44, 0).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 9.0F, 1.0F), PartPose.offset(x, 1.0F, z));
        }
        return LayerDefinition.create(mesh, 64, 32);
    }

    @Override public ModelPart root() { return root; }
    @Override public void setupAnim(ParasiteEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        head.yRot = netHeadYaw * Mth.DEG_TO_RAD * 0.45F;
        head.xRot = headPitch * Mth.DEG_TO_RAD * 0.35F;
        body.xRot = Mth.sin(ageInTicks * 0.08F) * 0.035F + limbSwingAmount * 0.08F;
        if (entity.getBehaviorState() == 1) body.xRot += 0.28F;
        if (entity.getBehaviorState() == 2) body.xRot -= 0.16F;
        if (entity.getBehaviorState() == 3) body.xRot += Mth.sin(ageInTicks * 0.16F) * 0.10F;
        for (int i = 0; i < legs.length; i++) {
            legs[i].xRot = Mth.cos(limbSwing * 0.6662F + (i % 2) * Mth.PI) * 1.15F * limbSwingAmount;
            legs[i].zRot = (i % 2 == 0 ? -1.0F : 1.0F) * 0.12F;
        }
        for (int i = 0; i < tendrils.length; i++) {
            tendrils[i].xRot = 0.18F + Mth.sin(ageInTicks * 0.07F + i * 1.4F) * 0.22F;
            if (entity.isGrabbing()) tendrils[i].xRot -= 0.45F;
        }
    }
}
