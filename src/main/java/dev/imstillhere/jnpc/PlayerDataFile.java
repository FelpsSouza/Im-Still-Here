/*
 * PlayerDataFile.java: lê o arquivo do jogador (playerdata/<uuid>.dat) sem precisar de um jogador criado.
 *
 * POR QUE EXISTE (port para a 1.21.1): o JNPC nasce lendo o .dat do jogador (ver JnpcManager.spawn). Na
 * 26.1.2 o jogo tinha PlayerList.loadPlayerData(NameAndId) e ServerPlayer.SavedPosition, que liam o
 * arquivo pelo nome e entregavam a dimensão, a posição e a rotação. Na 1.21.1 essas coisas não existem:
 * o PlayerDataStorage só lê o arquivo de um jogador que JÁ existe (load(Player)). Mas o JnpcManager precisa
 * saber a DIMENSÃO antes de criar o JNPC (o JNPC é criado já dentro de uma dimensão). Por isso esta classe
 * faz o mesmo que PlayerDataStorage.load faz por dentro (conferido nos fontes da 1.21.1):
 *   1. lê o .dat (ou, se ele falhar, o .dat_old, a cópia de segurança que o jogo mantém);
 *   2. passa o NBT pelo "DataFixer", que atualiza dados gravados por versões antigas do jogo.
 *
 * NBT: o formato de dados salvos da Minecraft (árvore de nomes e valores; CompoundTag é um "bloco" com
 * campos). DATAFIXER: o sistema da Mojang que converte dados antigos para o formato da versão atual.
 *
 * CONEXÕES: usado pelo JnpcManager (spawn e savedPosition), que repassa a posição ao SosEvents.
 */
package dev.imstillhere.jnpc;

import com.mojang.serialization.Dynamic;
import dev.imstillhere.ImStillHere;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/**
 * Leitura do .dat de um jogador pelo UUID.
 */
public final class PlayerDataFile {

	/**
	 * Onde o jogador estava gravado. Mesmos nomes de campos do ServerPlayer.SavedPosition da 26.1.2, para o
	 * resto do código (JnpcManager, SosEvents) ler igual.
	 *
	 * @param dimension a dimensão (campo "Dimension"), se gravada e válida
	 * @param position  a posição (campo "Pos"), se gravada
	 * @param rotation  para onde olha (campo "Rotation": x = giro para os lados, y = para cima e baixo)
	 */
	public record SavedPosition(Optional<ResourceKey<Level>> dimension, Optional<Vec3> position, Optional<Vec2> rotation) {

		/** Nenhuma informação (arquivo sem posição). */
		public static final SavedPosition EMPTY = new SavedPosition(Optional.empty(), Optional.empty(), Optional.empty());
	}

	/** Tipo dos números com vírgula de precisão dupla numa lista NBT (Tag.TAG_DOUBLE), como o jogo grava "Pos". */
	private static final int DOUBLE_LIST = Tag.TAG_DOUBLE;

	/** Tipo dos números com vírgula simples numa lista NBT (Tag.TAG_FLOAT), como o jogo grava "Rotation". */
	private static final int FLOAT_LIST = Tag.TAG_FLOAT;

	/** Construtor privado: a classe só tem métodos estáticos. */
	private PlayerDataFile() {
	}

	/**
	 * Lê o .dat do jogador, já atualizado para a versão atual do jogo.
	 *
	 * <p>Não chama os eventos do NeoForge de "arquivo do jogador carregado": quem cria o JNPC dispara o
	 * PlayerEvent.LoadFromFile depois (JnpcManager.spawn), como já fazia.
	 *
	 * @param server o servidor (pasta do mundo e DataFixer)
	 * @param uuid   o UUID do jogador
	 * @return o NBT do jogador, ou vazio se não há arquivo legível
	 */
	public static Optional<CompoundTag> read(MinecraftServer server, UUID uuid) {
		Path dir = playerDir(server);
		Optional<CompoundTag> tag = readFile(dir.resolve(uuid + ".dat"));
		if (tag.isEmpty()) {
			tag = readFile(dir.resolve(uuid + ".dat_old")); // a cópia de segurança, como no jogo
		}
		return tag.map(raw -> {
			// Versão dos dados gravada no arquivo (-1 = sem versão: dado muito antigo).
			int version = NbtUtils.getDataVersion(raw, -1);
			return DataFixTypes.PLAYER.updateToCurrentVersion(server.getFixerUpper(), raw, version);
		});
	}

	/**
	 * A pasta playerdata do mundo (a mesma que o PlayerDataStorage do jogo usa).
	 *
	 * @param server o servidor
	 * @return o caminho da pasta
	 */
	public static Path playerDir(MinecraftServer server) {
		return server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
	}

	/**
	 * Tira do NBT do jogador a dimensão, a posição e a rotação.
	 *
	 * <p>A dimensão é lida como o próprio jogo lê no login (PlayerList.placeNewPlayer, 1.21.1), aceitando
	 * também os formatos antigos de "Dimension".
	 *
	 * @param tag o NBT do jogador (de {@link #read})
	 * @return a posição gravada (campos vazios se faltarem no arquivo)
	 */
	public static SavedPosition savedPosition(CompoundTag tag) {
		Optional<ResourceKey<Level>> dimension = tag.contains("Dimension")
				? DimensionType.parseLegacy(new Dynamic<>(NbtOps.INSTANCE, tag.get("Dimension"))).result()
				: Optional.empty();
		Optional<Vec3> position = Optional.empty();
		ListTag pos = tag.getList("Pos", DOUBLE_LIST);
		if (pos.size() == 3) {
			position = Optional.of(new Vec3(pos.getDouble(0), pos.getDouble(1), pos.getDouble(2)));
		}
		Optional<Vec2> rotation = Optional.empty();
		ListTag rot = tag.getList("Rotation", FLOAT_LIST);
		if (rot.size() == 2) {
			rotation = Optional.of(new Vec2(rot.getFloat(0), rot.getFloat(1)));
		}
		return new SavedPosition(dimension, position, rotation);
	}

	/**
	 * Lê um arquivo NBT comprimido (o formato do .dat).
	 *
	 * @param file o arquivo
	 * @return o conteúdo, ou vazio se o arquivo não existe ou está estragado (o erro vai para o log)
	 */
	private static Optional<CompoundTag> readFile(Path file) {
		if (!Files.isRegularFile(file)) {
			return Optional.empty();
		}
		try {
			// unlimitedHeap: sem limite de tamanho (o jogo usa o mesmo para o arquivo do jogador).
			return Optional.of(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()));
		} catch (Exception e) {
			ImStillHere.LOGGER.warn("Could not read player data file {}: {}", file, e.toString());
			return Optional.empty();
		}
	}
}
