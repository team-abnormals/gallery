package com.teamabnormals.gallery.core.other;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Transformation;
import com.teamabnormals.gallery.core.Gallery;
import com.teamabnormals.gallery.core.GalleryConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.decoration.PaintingVariant;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.SimpleModelState;
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;

import java.util.*;

@OnlyIn(Dist.CLIENT)
@EventBusSubscriber(modid = Gallery.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public class DynamicPaintingItemRenderer extends BlockEntityWithoutLevelRenderer implements IClientItemExtensions {
	private static final Map<ResourceLocation, BakedModel> VARIANT_MODELS = new HashMap<>();
	public static final DynamicPaintingItemRenderer INSTANCE = new DynamicPaintingItemRenderer();

	public DynamicPaintingItemRenderer() {
		super(null, null);
	}

	@Override
	public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
		poseStack.pushPose();
		poseStack.translate(0.5F, 0.5F, 0.5F);
		poseStack.scale(-1.0F, 1.0F, -1.0F);

		ItemRenderer itemRenderer = Minecraft.getInstance().getItemRenderer();
		ModelManager modelManager = itemRenderer.getItemModelShaper().getModelManager();

		ResourceLocation paintingLocation = stack.getItemHolder().getKey().location();
		WrappedGeneratedItemModel wrapped = (WrappedGeneratedItemModel) modelManager.getModel(ModelResourceLocation.inventory(paintingLocation));
		BakedModel model = getVariant(stack).map(variant -> VARIANT_MODELS.computeIfAbsent(variant, key -> createPaintingModel(key, wrapped.getOriginal()))).orElse(wrapped.getOriginal());
		itemRenderer.render(stack, ItemDisplayContext.FIXED, true, poseStack, buffer, packedLight, packedOverlay, model);

		poseStack.popPose();
	}

	@SubscribeEvent
	public static void registerClientExtensions(RegisterClientExtensionsEvent event) {
		event.registerItem(INSTANCE, Items.PAINTING);
	}

	@SubscribeEvent
	public static void onModelBake(ModelEvent.ModifyBakingResult event) {
		VARIANT_MODELS.clear();
		if (GalleryConfig.CLIENT.paintingIcons.get()) {
			ModelResourceLocation paintingModel = ModelResourceLocation.inventory(Items.PAINTING.builtInRegistryHolder().key().location());
			BakedModel original = event.getModels().get(paintingModel);
			if (original != null) {
				event.getModels().put(paintingModel, new WrappedGeneratedItemModel(original));
			}
		}
	}

	private static BakedModel createPaintingModel(ResourceLocation variant, BakedModel original) {
		ResourceLocation texture = variant.withPrefix("item/painting/");
		TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(texture);
		if (!sprite.contents().name().equals(texture)) {
			return original;
		}

		List<BakedQuad> quads = UnbakedGeometryHelper.bakeElements(UnbakedGeometryHelper.createUnbakedItemElements(1, sprite), material -> sprite, new SimpleModelState(Transformation.identity()));
		Map<Direction, List<BakedQuad>> culledFaces = new EnumMap<>(Direction.class);
		for (Direction direction : Direction.values()) {
			culledFaces.put(direction, List.of());
		}

		return new SimpleBakedModel(quads, culledFaces, false, false, false, sprite, original.getTransforms(), ItemOverrides.EMPTY);
	}

	private static Optional<ResourceLocation> getVariant(ItemStack stack) {
		CustomData data = stack.getOrDefault(DataComponents.ENTITY_DATA, CustomData.EMPTY);
		if (!data.isEmpty() && Minecraft.getInstance().level != null) {
			Optional<Holder<PaintingVariant>> holder = data.read(Minecraft.getInstance().level.registryAccess().createSerializationContext(NbtOps.INSTANCE), Painting.VARIANT_MAP_CODEC).result();
			if (holder.isPresent()) {
				ResourceLocation variant = holder.get().getKey().location();
				if (variant.getNamespace().equals("minecraft")) {
					variant = Gallery.location(variant.getPath());
				}
				return Optional.of(variant);
			}
		}

		return Optional.empty();
	}

	@Override
	public BlockEntityWithoutLevelRenderer getCustomRenderer() {
		return INSTANCE;
	}

	public static class WrappedGeneratedItemModel extends BakedModelWrapper<BakedModel> {
		public WrappedGeneratedItemModel(BakedModel original) {
			super(original);
		}

		public BakedModel getOriginal() {
			return this.originalModel;
		}

		@Override
		public BakedModel applyTransform(ItemDisplayContext context, PoseStack poseStack, boolean leftHand) {
			this.originalModel.applyTransform(context, poseStack, leftHand);
			return this;
		}

		@Override
		public boolean isCustomRenderer() {
			return true;
		}
	}
}
