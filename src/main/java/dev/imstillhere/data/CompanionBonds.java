/*
 * CompanionBonds.java: o "laço" entre jogadores: quanto tempo cada par já passou perto um do outro.
 *
 * PARA QUE SERVE (decisão do usuário, 2026-12-29): o JNPC que segue alguém tolera alguns golpes dos
 * companheiros dessa pessoa. Quem não está no mesmo time vira companheiro pelo tempo próximo:
 * follow.companion_minutes somados a até follow.companion_range blocos.
 *
 * COMO CONTA: uma vez por segundo, para cada par de jogadores REAIS (JNPCs e espectadores não contam) na
 * mesma dimensão e perto um do outro. Conta sempre, mesmo sem JNPC no mundo: assim, quando alguém sai e o
 * JNPC aparece, ele já conhece os amigos de quem segue.
 *
 * QUANDO O LAÇO ACABA:
 *  - follow.companion_expire_days dias (de verdade, no calendário) sem os dois se encontrarem;
 *  - o companheiro passa do limite de golpes no JNPC (FollowTolerance chama breakBond).
 *
 * SavedData: dados guardados junto com o mundo. Arquivo no disco: world/data/im_still_here_companions.dat
 *
 * CONEXÕES: tick chamado pelo JnpcManager.onServerTick; lido e quebrado pelo FollowTolerance.
 */
package dev.imstillhere.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.imstillhere.ImStillHere;
import dev.imstillhere.config.ImStillHereConfig;
import dev.imstillhere.jnpc.JnpcPlayer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * O tempo que cada par de jogadores passou junto.
 */
public class CompanionBonds extends CodecSavedData<CompanionBonds> {

	/**
	 * O laço de um par.
	 *
	 * @param seconds    segundos que os dois já passaram perto um do outro
	 * @param lastMillis quando estiveram perto pela última vez (relógio do computador, em ms)
	 */
	private record Bond(long seconds, long lastMillis) {

		/** Receita de gravação de um laço. */
		private static final Codec<Bond> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.LONG.fieldOf("seconds").forGetter(Bond::seconds),
				Codec.LONG.fieldOf("last_millis").forGetter(Bond::lastMillis)
		).apply(instance, Bond::new));
	}

	/** Receita de gravação do arquivo: um mapa "par de jogadores" → laço. */
	public static final Codec<CompanionBonds> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.unboundedMap(Codec.STRING, Bond.CODEC).optionalFieldOf("bonds", Map.of()).forGetter(data -> Map.copyOf(data.bonds))
	).apply(instance, CompanionBonds::new));

	/** Nome do arquivo: {@code world/data/im_still_here_companions.dat} (ver CodecSavedData). */
	public static final String FILE_NAME = ImStillHere.MOD_ID + "_companions";

	/** De quantos em quantos ticks do servidor apagar os laços vencidos (1200 = 1 minuto). */
	private static final int PRUNE_INTERVAL_TICKS = 1200;

	/** Os laços, pela chave do par (ver {@link #key}). */
	private final Map<String, Bond> bonds = new HashMap<>();

	/** Sem laços (mundo novo). */
	public CompanionBonds() {
	}

	/**
	 * Laços lidos do arquivo.
	 *
	 * @param loaded os laços gravados
	 */
	private CompanionBonds(Map<String, Bond> loaded) {
		this.bonds.putAll(loaded);
	}

	/**
	 * A receita de gravação deste arquivo (ver CodecSavedData).
	 *
	 * @return o {@link #CODEC}
	 */
	@Override
	protected Codec<CompanionBonds> codec() {
		return CODEC;
	}

	/**
	 * Os laços do mundo.
	 *
	 * @param server o servidor
	 * @return os laços
	 */
	public static CompanionBonds get(MinecraftServer server) {
		return CodecSavedData.get(server, FILE_NAME, CompanionBonds::new, CODEC);
	}

	/**
	 * Soma um segundo a cada par de jogadores que está perto. Chamado uma vez por segundo pelo JnpcManager.
	 *
	 * @param server o servidor
	 */
	public static void tick(MinecraftServer server) {
		List<ServerPlayer> players = server.getPlayerList().getPlayers().stream()
				.filter(player -> !(player instanceof JnpcPlayer) && !player.isSpectator() && player.isAlive()).toList();
		if (players.size() < 2) {
			return; // ninguém para formar um par
		}
		CompanionBonds data = get(server);
		double range = ImStillHereConfig.FOLLOW_COMPANION_RANGE.get();
		long now = System.currentTimeMillis();
		// O segundo laço começa depois do primeiro: cada par é visto uma vez só.
		for (int i = 0; i < players.size(); i++) {
			for (int j = i + 1; j < players.size(); j++) {
				ServerPlayer first = players.get(i);
				ServerPlayer second = players.get(j);
				if (first.level() == second.level() && first.distanceToSqr(second) <= range * range) {
					String key = key(first.getUUID(), second.getUUID());
					Bond old = data.bonds.get(key);
					long seconds = old == null || isExpired(old, now) ? 0L : old.seconds();
					data.bonds.put(key, new Bond(seconds + 1L, now));
					data.setDirty();
				}
			}
		}
		if (server.getTickCount() % PRUNE_INTERVAL_TICKS == 0 && data.bonds.values().removeIf(bond -> isExpired(bond, now))) {
			data.setDirty();
		}
	}

	/**
	 * Diz se os dois já passaram tempo suficiente juntos (e se encontraram há pouco) para serem companheiros.
	 *
	 * @param first  o UUID de um jogador
	 * @param second o UUID do outro
	 * @return {@code true} se são companheiros pelo tempo próximo
	 */
	public boolean areCompanions(UUID first, UUID second) {
		Bond bond = this.bonds.get(key(first, second));
		return bond != null && !isExpired(bond, System.currentTimeMillis())
				&& bond.seconds() >= ImStillHereConfig.FOLLOW_COMPANION_MINUTES.get() * 60.0;
	}

	/**
	 * Quebra o laço: o tempo do par recomeça do zero.
	 *
	 * @param first  o UUID de um jogador
	 * @param second o UUID do outro
	 */
	public void breakBond(UUID first, UUID second) {
		if (this.bonds.remove(key(first, second)) != null) {
			this.setDirty();
		}
	}

	/**
	 * Diz se um laço venceu (follow.companion_expire_days sem os dois se encontrarem).
	 *
	 * @param bond o laço
	 * @param now  a hora atual (ms)
	 * @return {@code true} se venceu
	 */
	private static boolean isExpired(Bond bond, long now) {
		return now - bond.lastMillis() > TimeUnit.DAYS.toMillis(ImStillHereConfig.FOLLOW_COMPANION_EXPIRE_DAYS.get());
	}

	/**
	 * A chave de um par, igual para (A, B) e (B, A): o menor UUID sempre vem primeiro.
	 *
	 * @param first  o UUID de um jogador
	 * @param second o UUID do outro
	 * @return a chave
	 */
	private static String key(UUID first, UUID second) {
		return first.compareTo(second) <= 0 ? first + "_" + second : second + "_" + first;
	}
}
