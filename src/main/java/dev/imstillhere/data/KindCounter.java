/*
 * KindCounter.java: um contador "tipo → quantidade" com tamanho limitado, para o registro da sessão do
 * Diário de Expedição (Fase 6, evento 2).
 *
 * POR QUE LIMITADO: no All The Mods existem milhares de itens e de mobs. Um JNPC que passa 24 h
 * coletando de tudo poderia gravar centenas de tipos no .dat do jogador. A decisão do usuário
 * (2026-12-10) é que o registro gravado seja pequeno: por isso guardamos só os tipos mais frequentes
 * (até MAX_KINDS) e juntamos o resto num número único, "outros".
 *
 * COMO O LIMITE FUNCIONA: com a lista cheia, um tipo novo só entra se a quantidade dele for maior que a
 * do menor tipo guardado; nesse caso o menor sai e a quantidade dele vai para "outros". É uma
 * aproximação dos "mais frequentes" (um tipo que chega aos poucos pode ficar em "outros"), mas o total
 * nunca se perde: tipos + outros = tudo o que foi contado.
 *
 * MUTÁVEL: diferente da maioria dos dados do mod (records), este objeto muda no lugar. O registro da
 * sessão recebe uma soma a cada item coletado; criar uma cópia do mapa a cada item seria desperdício.
 * O NeoForge grava o attachment lendo o estado atual na hora de salvar o .dat.
 *
 * CONEXÕES: usado por JournalSession (itens, mortes, tarefas e viagens da sessão).
 */
package dev.imstillhere.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Contador de tipos (ex.: "minecraft:cobblestone" → 64) com um teto de tipos e o resto em "outros".
 */
public final class KindCounter {

	/**
	 * Quantos tipos diferentes ficam guardados. 16 cobre com folga uma sessão comum (uma mineração de
	 * ferro dá pedregulho, minério, carvão e mais 2 ou 3 tipos) e mantém o .dat pequeno. Para mudar,
	 * troque aqui: os arquivos antigos continuam abrindo (só a próxima soma passa a usar o teto novo).
	 */
	public static final int MAX_KINDS = 16;

	/** Codec: como o contador é gravado no NBT ({@code counts} e {@code other}). */
	public static final Codec<KindCounter> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			// unboundedMap: um mapa "texto -> número" no arquivo (ex.: minecraft:zombie: 3).
			Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("counts", Map.of()).forGetter(KindCounter::counts),
			Codec.INT.optionalFieldOf("other", 0).forGetter(KindCounter::other)
	).apply(instance, KindCounter::new));

	/** Os tipos guardados, na ordem em que entraram. */
	private final Map<String, Integer> counts;

	/** Soma de tudo o que ficou de fora da lista (tipos que não couberam no teto). */
	private int other;

	/** Contador vazio. */
	public KindCounter() {
		this(Map.of(), 0);
	}

	/**
	 * Contador com valores lidos do arquivo.
	 *
	 * @param counts os tipos e quantidades (copiados para um mapa que pode mudar)
	 * @param other  a soma dos "outros"
	 */
	public KindCounter(Map<String, Integer> counts, int other) {
		this.counts = new LinkedHashMap<>(counts);
		this.other = other;
	}

	/**
	 * Soma uma quantidade a um tipo, respeitando o teto de tipos (ver o cabeçalho do arquivo).
	 *
	 * @param kind   o tipo (ex.: o id do item)
	 * @param amount quanto somar (0 ou menos: nada muda)
	 */
	public void add(String kind, int amount) {
		if (amount <= 0) {
			return;
		}
		Integer current = this.counts.get(kind);
		if (current != null) {
			this.counts.put(kind, current + amount);
			return;
		}
		if (this.counts.size() < MAX_KINDS) {
			this.counts.put(kind, amount);
			return;
		}
		// Lista cheia: o tipo novo só entra no lugar do menor, se for maior que ele.
		Map.Entry<String, Integer> smallest = null;
		for (Map.Entry<String, Integer> entry : this.counts.entrySet()) {
			if (smallest == null || entry.getValue() < smallest.getValue()) {
				smallest = entry;
			}
		}
		if (smallest != null && smallest.getValue() < amount) {
			this.other += smallest.getValue();
			this.counts.remove(smallest.getKey());
			this.counts.put(kind, amount);
		} else {
			this.other += amount;
		}
	}

	/**
	 * Marca que um tipo apareceu, sem somar nada se ele já está na lista (usado para as tarefas: "fez
	 * patrulha nesta sessão", não "quantas vezes começou a patrulha", que contaria cada volta do longe).
	 *
	 * @param kind o tipo
	 */
	public void mark(String kind) {
		if (!this.counts.containsKey(kind)) {
			add(kind, 1);
		}
	}

	/** @return os tipos guardados, só para leitura */
	public Map<String, Integer> counts() {
		return Collections.unmodifiableMap(this.counts);
	}

	/** @return a soma dos tipos que ficaram de fora da lista */
	public int other() {
		return this.other;
	}

	/** @return a soma de tudo (tipos guardados + outros) */
	public int total() {
		int sum = this.other;
		for (int value : this.counts.values()) {
			sum += value;
		}
		return sum;
	}

	/** @return {@code true} se nada foi contado */
	public boolean isEmpty() {
		return this.counts.isEmpty() && this.other == 0;
	}
}
