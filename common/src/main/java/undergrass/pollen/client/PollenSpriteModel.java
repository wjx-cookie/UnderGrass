package undergrass.pollen.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import undergrass.entity.PollenSprite;

/**
 * 花粉精灵模型：暂时借用悦灵的外形，**几何自写、贴图整份复制**，
 * 不引用 minecraft:allay 的模型层或贴图路径。贴图是 32×32 的蓝色渐变，
 * 各部件 UV 都落在不透明区域；日后换成正式模型只改这个类。
 */
public final class PollenSpriteModel extends HierarchicalModel<PollenSprite> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath("undergrass", "pollen_sprite"), "main");

    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart rightWing;
    private final ModelPart leftWing;

    public PollenSpriteModel(ModelPart root) {
        this.root = root;
        this.head = root.getChild("body").getChild("head");
        this.rightWing = root.getChild("body").getChild("right_wing");
        this.leftWing = root.getChild("body").getChild("left_wing");
    }

    /** 32×32 贴图，与复制过来的悦灵贴图一致。 */
    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-2.5F, -3.0F, -1.5F, 5.0F, 6.0F, 3.0F),
                PartPose.offset(0.0F, 17.0F, 0.0F));
        body.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.0F, -6.0F, -3.0F, 6.0F, 6.0F, 6.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("right_arm", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-4.0F, -1.0F, -1.0F, 2.0F, 4.0F, 2.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("left_arm", CubeListBuilder.create()
                .texOffs(0, 0).addBox(2.0F, -1.0F, -1.0F, 2.0F, 4.0F, 2.0F),
                PartPose.ZERO);
        body.addOrReplaceChild("right_wing", CubeListBuilder.create()
                .texOffs(16, 0).addBox(-5.0F, -3.0F, 1.0F, 3.0F, 5.0F, 0.5F),
                PartPose.ZERO);
        body.addOrReplaceChild("left_wing", CubeListBuilder.create()
                .texOffs(16, 0).addBox(2.0F, -3.0F, 1.0F, 3.0F, 5.0F, 0.5F),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public ModelPart root() {
        return root;
    }

    @Override
    public void setupAnim(PollenSprite entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        head.xRot = headPitch * 0.017453292F;
        head.yRot = netHeadYaw * 0.017453292F;
        float flap = Mth.cos(ageInTicks * 0.6F) * 0.45F;
        rightWing.zRot = -flap;
        leftWing.zRot = flap;
    }
}
