package dev.craftboy.client;

/**
 * Dónde está cada mano, la consola y el cartucho en cada instante. Sin nada de Minecraft.
 * "Lienzo": coordenadas de la consola (440 de ancho, Y hacia abajo, Z negativa hacia el jugador).
 * "Grupo": espacio 3D en el que se dibujan los brazos (X derecha, Y arriba, Z hacia el jugador).
 */
final class Choreography {
	static final int NONE = 0, INSERT = 1, EJECT = 2, SWITCH = 3;
	/** Cuánto baja la consola respecto a las manos, y tamaño de una unidad del lienzo. */
	static final float DROP = 0.17f, SIZE = 0.77f / 440f;
	/** Superficies del modelo, en el lienzo. */
	private static final float TOP = -10, KNOB_X = 75, KNOB_BOTTOM = 220, KNOB_Z = -10;

	/** Brazo: posición y giro (cuaternión x, y, z, w) antes de dibujar la mano del jugador. */
	static final class Arm {
		final float[] pos, rot;

		Arm(float[] pos, float[] rot) { this.pos = pos; this.rot = rot; }
	}

	static final class Frame {
		Arm right, left;
		float tip, slider, cartX, cartY, cartZ, cartYaw;
		float moveX, moveY, moveZ, roll, yaw, pitch;
		boolean cartridge;
	}

	static Frame compute(int kind, float time, boolean powered, boolean turningOn, boolean cartridgeInHand) {
		Frame f = new Frame();
		f.slider = powered ? 1 : 0;
		f.right = arm(1, null, null, 0);
		f.left = arm(-1, null, null, 0);
		f.cartridge = cartridgeInHand;
		float[] rest = {-80, 150, -45};
		if (kind == SWITCH) {
			float reach = smooth(time / 0.32f) * (1 - smooth((time - 0.72f) / 0.28f));
			float move = smooth((time - 0.42f) / 0.18f);
			f.slider = turningOn ? move : 1 - move;
			f.tip = -1.6f * bump(time); // enseña el canto de abajo, donde está el interruptor
			// El dedo llega desde abajo, toca el botón y lo arrastra
			float x = KNOB_X + 30 * (f.slider - 0.5f);
			float gap = 45 * (1 - smooth((time - 0.2f) / 0.2f)) + 45 * smooth((time - 0.65f) / 0.15f);
			f.left = touch(-1, group(x, KNOB_BOTTOM + gap, KNOB_Z), new float[] {-0.7f, -0.65f, 0.3f}, reach, 1, reach);
			if (cartridgeInHand) place(f, rest, 180);
		} else if (kind == INSERT || kind == EJECT) {
			float t = kind == INSERT ? time : 1 - time; // sacar es lo mismo al revés
			f.cartridge = true;
			f.tip = bump(t);
			float grab = smooth(t / 0.16f);             // la mano pasa de debajo a arriba del cartucho
			float lift = smooth((t - 0.16f) / 0.28f);   // lo sube por fuera de la consola
			float over = smooth((t - 0.42f) / 0.22f);   // hasta colocarse sobre la ranura
			float push = smooth((t - 0.68f) / 0.18f);   // y lo empuja hacia dentro
			float leave = smooth((t - 0.87f) / 0.13f);
			float x = mix(mix(rest[0], 10, lift), 221.5f, over);
			float y = mix(mix(mix(rest[1], -60, lift), -78, over), 48.5f, push);
			float z = mix(rest[2], 26.5f, smooth((t - 0.24f) / 0.34f));
			place(f, new float[] {x, y, z}, 180 * (1 - over));
			float[] onTop = group(x - 25, Math.min(y - 22, TOP - 4), z + 6); // agarra el borde sin bajar de la tapa
			float[] fromLeft = {-0.7f, 0.25f, 0.68f};
			if (leave > 0) {
				// Se retira hacia fuera antes de volver a su sitio
				float[] direction = lerp(fromLeft, vanillaAxis(-1), smooth(leave * 1.4f - 0.4f));
				float[] hand = bezier(onTop, group(-60, -110, -40), group(-190, 150, 40), vanillaTip(-1), leave);
				f.left = touch(-1, hand, direction, 1, -1, 1 - smooth(leave * 2 - 1));
			} else if (grab < 1) {
				float[] under = group(x, y + 45, z), side = group(x - 130, y, z - 30);
				float[] hand = bezier(under, side, side, onTop, grab);
				f.left = touch(-1, hand, lerp(vanillaAxis(-1), fromLeft, grab), 1, -1, grab);
			} else {
				f.left = touch(-1, onTop, fromLeft, 1, -1, 1);
			}
			if (kind == EJECT) { // al final la mano guarda el cartucho
				float pocket = smooth((0.22f - t) / 0.22f);
				f.cartY += 340 * pocket;
				f.cartX -= 80 * pocket;
				f.left = shifted(f.left, -80 * SIZE * pocket, -340 * SIZE * pocket, 0);
			}
		} else if (cartridgeInHand) {
			place(f, rest, 180);
			f.left = arm(-1, group(rest[0], rest[1] + 45, rest[2]), vanillaAxis(-1), 1);
		}
		return f;
	}

	/**
	 * Sacar y guardar (equip de 0 a 1), respiración, reacción a los botones y golpes al encajar.
	 * Mueve todo el conjunto a la vez, así las manos no se despegan de la consola.
	 */
	static void motion(Frame f, int kind, float time, float equip, float clock, float[] gesture, float zoom) {
		float pressX = gesture[0], pressY = gesture[1], dip = Math.max(gesture[2], Math.max(gesture[3], gesture[4]));
		// La mano derecha saca la consola de la cadera con un pequeño rebote; la izquierda llega después
		float u = Math.max(0, Math.min(1, equip / 0.85f)) - 1;
		float k = 1 - (1 + 2.2f * u * u * u + 1.2f * u * u);
		f.moveX = 0.42f * k;
		f.moveY = -0.66f * k;
		f.moveZ = 0.1f * k;
		f.roll = -70 * k;
		f.yaw = 45 * k;
		f.pitch = -25 * k;
		float away = 1 - smooth((equip - 0.5f) / 0.5f);
		f.left = shifted(f.left, -0.3f * away, -0.6f * away, 0.05f * away);
		if (f.cartridge && kind == NONE) {
			f.cartX -= 0.3f * away / SIZE;
			f.cartY += 0.6f * away / SIZE;
		}
		f.moveY += 0.004f * (float) Math.sin(clock * 0.09f) - 0.01f * dip;
		f.roll += 0.5f * (float) Math.sin(clock * 0.047f) - 1.5f * pressX;
		f.yaw += 4 * pressX;
		f.pitch += 3.5f * pressY;
		if (kind == INSERT) f.moveY -= 0.04f * pulse(time, 0.84f, 0.14f);
		if (kind == EJECT) f.moveY += 0.03f * pulse(time, 0.14f, 0.16f);
		if (kind == SWITCH) {
			f.roll += 3 * pulse(time, 0.5f, 0.14f);
			f.moveY += 0.012f * pulse(time, 0.5f, 0.14f);
		}
		gestures(f, kind, time, equip, clock, gesture, zoom);
	}

	/**
	 * Gestos propios de cada brazo. Giran alrededor de la punta de la mano: se mueven codo
	 * y antebrazo sin que los dedos se despeguen de lo que están tocando.
	 */
	private static void gestures(Frame f, int kind, float time, float equip, float clock, float[] g, float zoom) {
		float[] r = new float[6], l = new float[6]; // x, y, z de la mano y giro x, y, z en grados
		float breath = (float) Math.sin(clock * 0.09f);
		r[3] += 2 * breath;
		l[3] += 2 * (float) Math.sin(clock * 0.09f - 0.6f);
		// Al enfocar, los codos se recogen
		r[4] -= 8 * zoom;
		l[4] += 8 * zoom;
		r[1] += 0.008f * zoom;
		l[1] += 0.008f * zoom;
		// De vez en cuando cada mano reajusta el agarre
		if (kind == NONE && equip >= 1) {
			float cycle = clock % 190;
			float right = pulse(cycle, 120, 20), left = pulse(cycle, 146, 20);
			r[1] -= 0.035f * right;
			r[5] += 10 * right;
			l[1] -= 0.035f * left;
			l[5] -= 10 * left;
		}
		// Botones: la derecha pulsa A y B, la izquierda guía la cruceta, cada hombro su gatillo
		r[0] -= 0.025f * g[2];
		r[1] += 0.022f * g[2];
		r[3] -= 9 * g[2];
		r[5] -= 7 * g[2];
		l[0] += 0.025f * g[0];
		l[1] -= 0.022f * g[1];
		l[3] += 7 * g[1];
		l[4] += 10 * g[0];
		l[1] += 0.035f * g[3];
		l[5] += 11 * g[3];
		r[1] += 0.035f * g[4];
		r[5] -= 11 * g[4];
		// Sacar y guardar: el codo derecho describe un arco y la mano izquierda llega girando
		float out = 1 - equip;
		r[5] += 28 * (float) Math.sin(Math.PI * equip);
		r[3] += 20 * out;
		float join = smooth((equip - 0.45f) / 0.55f);
		float arc = (float) Math.sin(Math.PI * join);
		l[0] -= 0.1f * arc;
		l[1] += 0.06f * arc - 0.03f * pulse(equip, 0.84f, 0.16f);
		l[5] -= 35 * (1 - join);
		if (kind == SWITCH) {
			float windup = pulse(time, 0, 0.18f), flick = pulse(time, 0.6f, 0.22f);
			l[0] -= 0.05f * windup + 0.04f * flick;
			l[1] -= 0.05f * windup + 0.04f * flick;
			l[5] += 14 * flick - 8 * windup;
			r[5] -= 11 * bump(time);
			r[1] -= 0.014f * bump(time);
		}
		if (kind == INSERT) {
			float swing = pulse(time, 0.12f, 0.5f), windup = pulse(time, 0.6f, 0.12f), tap = pulse(time, 0.855f, 0.07f);
			l[5] += 16 * swing;
			l[3] -= 10 * swing;
			l[1] += 0.05f * windup + 0.06f * tap; // toma impulso, empuja y remata con un toque
			f.cartY -= 0.05f * windup / SIZE;
			float brace = pulse(time, 0.74f, 0.24f); // la derecha aguanta el empujón
			r[1] += 0.022f * brace;
			r[3] -= 9 * brace;
			r[5] -= 12 * brace;
		}
		if (kind == EJECT) {
			float brace = pulse(time, 0.04f, 0.28f), turn = pulse(time, 0.3f, 0.5f);
			r[1] += 0.022f * brace;
			r[5] -= 12 * brace;
			l[5] += 16 * turn;
		}
		f.right = twist(f.right, 1, r);
		f.left = twist(f.left, -1, l);
	}

	private static Arm twist(Arm a, int side, float[] m) {
		float rad = (float) (Math.PI / 180);
		float[] turn = multiply(multiply(axisAngle(0, 0, 1, m[5] * rad), axisAngle(0, 1, 0, m[4] * rad)), axisAngle(1, 0, 0, m[3] * rad));
		float[] local = tipLocal(side);
		float[] tip = add(add(a.pos, rotate(a.rot, local)), new float[] {m[0], m[1], m[2]});
		float[] rot = multiply(turn, a.rot);
		return new Arm(subtract(tip, rotate(rot, local)), rot);
	}

	private static float pulse(float t, float from, float length) {
		float x = (t - from) / length;
		return x <= 0 || x >= 1 ? 0 : (float) Math.sin(Math.PI * x);
	}

	private static Arm shifted(Arm a, float x, float y, float z) {
		return new Arm(add(a.pos, new float[] {x, y, z}), a.rot);
	}

	private static void place(Frame f, float[] at, float yaw) {
		f.cartX = at[0]; f.cartY = at[1]; f.cartZ = at[2]; f.cartYaw = yaw;
	}

	/** Punto del lienzo pasado al espacio de los brazos. */
	static float[] group(float x, float y, float z) {
		return new float[] {SIZE * (x - 220), -DROP - SIZE * (y - 115), -SIZE * z};
	}

	// ---- Brazo del jugador ----

	/** Punta de la mano en las coordenadas del brazo (incluye su pivote y su leve inclinación). side: 1 derecha, -1 izquierda. */
	static float[] tipLocal(int side) {
		float[] end = rotate(axisAngle(0, 0, 1, side * 0.1f), new float[] {-side / 16f, 10 / 16f, 0});
		return new float[] {-side * 5 / 16f + end[0], 2 / 16f + end[1], end[2]};
	}

	private static float[] axisLocal(int side) {
		return rotate(axisAngle(0, 0, 1, side * 0.1f), new float[] {0, -1, 0});
	}

	/** El giro que usa el juego para sostener un mapa. */
	private static float[] vanillaRotation(int side) {
		float rad = (float) (Math.PI / 180);
		return multiply(multiply(multiply(axisAngle(0, 1, 0, 90 * rad), axisAngle(0, 1, 0, 92 * rad)),
				axisAngle(1, 0, 0, 45 * rad)), axisAngle(0, 0, 1, side * -41 * rad));
	}

	private static float[] vanillaTip(int side) {
		Arm a = arm(side, null, null, 0);
		return add(a.pos, rotate(a.rot, tipLocal(side)));
	}

	/** Cartucho solo en una mano (sin consola): la mano lo sujeta por debajo. side: 1 derecha, -1 izquierda. */
	static Frame held(int side) {
		Frame f = new Frame();
		float x = 220 + side * 0.25f / SIZE, y = 115 + (0.19f - DROP) / SIZE;
		place(f, new float[] {x, y, 0}, 180 + side * 12);
		f.cartridge = true;
		Arm a = arm(side, group(x + side * 25, y + 68, 8), new float[] {side * 0.35f, -0.8f, 0.5f}, 1);
		if (side > 0) f.right = a; else f.left = a;
		return f;
	}

	private static float[] bezier(float[] a, float[] b, float[] c, float[] d, float t) {
		float[] ab = lerp(a, b, t), bc = lerp(b, c, t), cd = lerp(c, d, t);
		return lerp(lerp(ab, bc, t), lerp(bc, cd, t), t);
	}

	private static float[] vanillaAxis(int side) {
		return rotate(vanillaRotation(side), axisLocal(side));
	}

	/**
	 * Con weight 0 es el agarre normal del mapa. Con weight 1 la punta de la mano está en "tip"
	 * y el brazo se aleja de ella en la dirección "direction".
	 */
	private static Arm arm(int side, float[] tip, float[] direction, float weight) {
		float[] rotation = vanillaRotation(side), local = tipLocal(side);
		float[] normal = rotate(rotation, new float[] {local[0] + side * 0.3f, local[1] - 1.1f, local[2] + 0.45f});
		if (weight <= 0) return new Arm(subtract(normal, rotate(rotation, local)), rotation);
		float[] from = vanillaAxis(side);
		float[] to = normalize(lerp(from, normalize(direction), weight));
		float[] turned = multiply(between(from, to), rotation);
		return new Arm(subtract(lerp(normal, tip, weight), rotate(turned, local)), turned);
	}

	/**
	 * Como arm(), pero lo que se coloca en "point" es el borde de la mano (edge 1: el más alto;
	 * -1: el más bajo), de modo que el resto de la mano queda a un solo lado y no atraviesa nada.
	 */
	private static Arm touch(int side, float[] point, float[] direction, float weight, int edge, float amount) {
		Arm a = arm(side, point, direction, weight);
		if (weight <= 0) return a;
		float[] sum = new float[3];
		float total = 0;
		float[] tilt = axisAngle(0, 0, 1, side * 0.1f);
		for (int i = 0; i < 4; i++) {
			float x = ((i & 1) == 0 ? -2 : 2) - side, z = (i & 2) == 0 ? -2 : 2;
			float[] corner = add(new float[] {-side * 5 / 16f, 2 / 16f, 0},
					rotate(tilt, new float[] {x / 16f, 10 / 16f, z / 16f}));
			float[] offset = subtract(rotate(a.rot, corner), rotate(a.rot, tipLocal(side)));
			float share = (float) Math.exp(edge * offset[1] * 60); // media suave para que no dé saltos
			for (int k = 0; k < 3; k++) sum[k] += offset[k] * share;
			total += share;
		}
		float k = amount / total;
		float[] moved = {a.pos[0] - k * sum[0], a.pos[1] - k * sum[1], a.pos[2] - k * sum[2]};
		return new Arm(moved, a.rot);
	}

	// ---- Matemáticas ----

	static float smooth(float t) {
		t = Math.max(0, Math.min(1, t));
		return t * t * t * (t * (t * 6 - 15) + 10); // arranca y frena con suavidad
	}

	/** Entra, se mantiene y vuelve. */
	static float bump(float t) { return smooth(Math.min(t, 1 - t) / 0.22f); }

	private static float mix(float a, float b, float t) { return a + (b - a) * t; }

	private static float[] lerp(float[] a, float[] b, float t) {
		return new float[] {mix(a[0], b[0], t), mix(a[1], b[1], t), mix(a[2], b[2], t)};
	}

	static float[] add(float[] a, float[] b) { return new float[] {a[0] + b[0], a[1] + b[1], a[2] + b[2]}; }

	private static float[] subtract(float[] a, float[] b) { return new float[] {a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }

	private static float[] normalize(float[] v) {
		float n = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
		return new float[] {v[0] / n, v[1] / n, v[2] / n};
	}

	static float[] axisAngle(float x, float y, float z, float angle) {
		float s = (float) Math.sin(angle / 2);
		return new float[] {x * s, y * s, z * s, (float) Math.cos(angle / 2)};
	}

	private static float[] multiply(float[] a, float[] b) {
		return new float[] {
				a[3] * b[0] + a[0] * b[3] + a[1] * b[2] - a[2] * b[1],
				a[3] * b[1] - a[0] * b[2] + a[1] * b[3] + a[2] * b[0],
				a[3] * b[2] + a[0] * b[1] - a[1] * b[0] + a[2] * b[3],
				a[3] * b[3] - a[0] * b[0] - a[1] * b[1] - a[2] * b[2]};
	}

	static float[] rotate(float[] q, float[] v) {
		float[] r = multiply(multiply(q, new float[] {v[0], v[1], v[2], 0}), new float[] {-q[0], -q[1], -q[2], q[3]});
		return new float[] {r[0], r[1], r[2]};
	}

	private static float[] between(float[] a, float[] b) {
		float[] q = {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0],
				1 + a[0] * b[0] + a[1] * b[1] + a[2] * b[2]};
		float n = (float) Math.sqrt(q[0] * q[0] + q[1] * q[1] + q[2] * q[2] + q[3] * q[3]);
		return new float[] {q[0] / n, q[1] / n, q[2] / n, q[3] / n};
	}
}
