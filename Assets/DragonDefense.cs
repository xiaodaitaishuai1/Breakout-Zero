using System.Collections.Generic;
using UnityEngine;

namespace NeonDash
{
    public sealed class DragonDefense : MonoBehaviour
    {
        const float Width = 400;
        const float LaneScale = 167;
        const float FieldTop = 110;
        static readonly Color Night = new Color32(19, 18, 41, 255);
        static readonly Color Back = new Color32(36, 31, 66, 255);
        static readonly Color Floor = new Color32(42, 36, 75, 255);
        static readonly Color Grid = new Color32(77, 62, 117, 255);
        static readonly Color White = new Color32(255, 247, 226, 255);
        static readonly Color Muted = new Color32(192, 180, 216, 255);
        static readonly Color Gold = new Color32(255, 214, 104, 255);
        static readonly Color Pink = new Color32(255, 114, 150, 255);
        static readonly Color Ice = new Color32(135, 217, 255, 255);
        readonly Battle battle = new Battle();
        readonly Dictionary<int, GUIStyle> labels = new Dictionary<int, GUIStyle>();
        Font font;
        Texture2D scout, armor, core, glow;
        AudioSource audioSource;
        AudioClip hitSound, blastSound, armorSound;
        float scale, height, offsetX, offsetY, aim, flash;
        bool started;
        int lastBlasts, lastArmor, lastHearts;

        void Awake()
        {
            Application.targetFrameRate = 60;
            Screen.orientation = ScreenOrientation.Portrait;
            var camera = gameObject.AddComponent<Camera>();
            camera.clearFlags = CameraClearFlags.SolidColor;
            camera.backgroundColor = Night;
            camera.cullingMask = 0;
            gameObject.AddComponent<AudioListener>();
            audioSource = gameObject.AddComponent<AudioSource>();
            audioSource.playOnAwake = false;
            hitSound = MakeSound("Hit", .065f, 660, 280, .14f);
            armorSound = MakeSound("Armor", .13f, 470, 175, .44f);
            blastSound = MakeSound("Blast", .25f, 140, 43, .68f);
            font = Resources.Load<Font>("NeonDashUI");
            scout = Resources.Load<Texture2D>("Dragons/scout");
            armor = Resources.Load<Texture2D>("Dragons/armor");
            core = Resources.Load<Texture2D>("Dragons/core");
            glow = MakeGlow();
        }

        void Update()
        {
            var safe = Screen.safeArea;
            scale = Mathf.Min(safe.width / Width, safe.height / 640f);
            if (scale <= 0) return;
            offsetX = safe.xMin + (safe.width - Width * scale) * .5f;
            offsetY = Screen.height - safe.yMax;
            height = safe.height / scale;
            flash = Mathf.MoveTowards(flash, 0, Time.unscaledDeltaTime * 4);
            if (!started || battle.Ended) return;

            if (Input.touchCount > 0) aim = AimAt(Input.GetTouch(0).position.x);
            else if (Input.GetMouseButton(0)) aim = AimAt(Input.mousePosition.x);
            else if (Input.GetKey(KeyCode.LeftArrow) || Input.GetKey(KeyCode.A)) aim = -.86f;
            else if (Input.GetKey(KeyCode.RightArrow) || Input.GetKey(KeyCode.D)) aim = .86f;

            int previousKills = battle.Kills;
            battle.Step(Time.unscaledDeltaTime, aim);
            if (battle.CoreBlasts > lastBlasts)
            {
                flash = 1;
                audioSource.PlayOneShot(blastSound);
            }
            else if (battle.ArmorBreaks > lastArmor) audioSource.PlayOneShot(armorSound);
            else if (battle.Kills > previousKills || battle.Hearts < lastHearts)
                audioSource.PlayOneShot(hitSound);
            lastBlasts = battle.CoreBlasts;
            lastArmor = battle.ArmorBreaks;
            lastHearts = battle.Hearts;
        }

        float AimAt(float x) => ((x - offsetX) / scale - Width * .5f) / LaneScale;
        float FieldHeight => height - FieldTop - 79;
        float X(float lane) => 200 + lane * LaneScale;
        float Y(float progress) => FieldTop + progress * FieldHeight;

        void OnGUI()
        {
            if (scale <= 0) return;
            Fill(new Rect(0, 0, Screen.width, Screen.height), Night);
            GUI.matrix = Matrix4x4.TRS(new Vector3(offsetX, offsetY, 0), Quaternion.identity,
                new Vector3(scale, scale, 1));
            DrawField();
            DrawHud();
            if (!started || battle.Ended) DrawOverlay();
            GUI.matrix = Matrix4x4.identity;
        }

        void DrawField()
        {
            Fill(new Rect(0, 0, Width, height), Back);
            var field = new Rect(14, FieldTop, 372, FieldHeight + 12);
            Fill(field, Floor, 22);
            Fill(new Rect(21, FieldTop + 30, 358, FieldHeight - 32), Tint(Grid, .12f), 14);
            for (int row = 1; row < 10; row++)
                Fill(new Rect(26, Y(row * .09f), 348, 1), Tint(Grid, .56f));
            for (int column = 0; column < 3; column++)
            {
                float x = 84 + column * 116;
                Fill(new Rect(x - 1, FieldTop + 15, 2, FieldHeight - 50), Tint(Grid, .40f));
                for (int dash = 1; dash <= 5; dash++)
                    Fill(new Rect(x - 8, Y(.105f * dash), 16, 3), Tint(Muted, .20f), 2);
            }
            float line = Y(Battle.DefenseLine);
            Fill(new Rect(24, line - 5, 352, 20), Tint(Pink, .18f), 9);
            Fill(new Rect(28, line, 344, 2), Tint(Pink, .88f), 2);
            for (int i = 0; i < 16; i++)
                Fill(new Rect(29 + i * 22, line + 6, 11, 2), Tint(Pink, .60f), 1);

            foreach (Shot shot in battle.Shots)
                Fill(new Rect(X(shot.X) - 2, Y(shot.Y) - 10, 4, 21), Ice, 2);
            foreach (Dragon enemy in battle.Enemies) DrawDragon(enemy);
            foreach (Effect effect in battle.Effects) DrawEffect(effect);
            DrawTurret(X(battle.Player), line + 18);
            if (flash > 0) Fill(field, Tint(Gold, flash * .12f), 22);
        }

        void DrawDragon(Dragon enemy)
        {
            float x = X(enemy.X);
            float y = Y(enemy.Y);
            bool small = enemy.Kind == DragonKind.Scout;
            float size = small ? 57 : 87;
            float bounce = Mathf.Abs(Mathf.Sin(battle.Time * (small ? 13 : 9) + enemy.X * 13)) *
                (small ? 5 : 3);
            y -= bounce;
            var sprite = enemy.Kind == DragonKind.Core ? core : enemy.Armor > 0 ? armor : scout;
            if (enemy.Kind == DragonKind.Core)
            {
                float pulse = .34f + .17f * Mathf.Sin(battle.Time * 11);
                Image(new Rect(x - 53, y - 42, 106, 96), glow, Tint(Gold, pulse));
            }
            if (enemy.HitFlash > 0)
            {
                x += Mathf.Sin(enemy.HitFlash * 180) * 3;
                y -= enemy.HitFlash * 30;
            }
            Image(new Rect(x - size / 2, y - size * .58f, size, size), sprite, Color.white);
            if (!small)
            {
                Color bar = enemy.Kind == DragonKind.Core ? Gold : enemy.Armor > 0 ? Ice : Pink;
                float progress = enemy.Kind == DragonKind.Core ? enemy.Hp / 2f :
                    enemy.Armor > 0 ? enemy.Armor / 3f : enemy.Hp / 4f;
                Fill(new Rect(x - 21, y - 44, 42, 5), Night, 3);
                Fill(new Rect(x - 20, y - 43, 40 * progress, 3), bar, 2);
            }
        }

        void DrawEffect(Effect effect)
        {
            float x = X(effect.X);
            float y = Y(effect.Y);
            float progress = effect.Age / .8f;
            float alpha = 1 - progress;
            if (effect.Kind == EffectKind.Blast)
            {
                float growth = Mathf.Lerp(.18f, 1.15f, Mathf.Sqrt(progress));
                float rx = LaneScale * Battle.BlastWidth * growth;
                float ry = FieldHeight * Battle.BlastHeight * growth;
                Image(new Rect(x - rx, y - ry, rx * 2, ry * 2), glow, Tint(Gold, alpha * .65f));
                for (int i = 0; i < 24; i++)
                {
                    float angle = i * (Mathf.PI * 2 / 24);
                    Fill(new Rect(x + rx * Mathf.Cos(angle) - 3, y + ry * Mathf.Sin(angle) - 2, 6, 4),
                        Tint(i % 3 == 0 ? White : Gold, alpha), 2);
                }
                if (effect.Chain >= 2)
                    Label(new Rect(x - 72, y - 44 - progress * 19, 144, 32),
                        $"连爆 ×{effect.Chain}", 23, Tint(Gold, alpha), TextAnchor.MiddleCenter);
                return;
            }

            Color color = effect.Kind == EffectKind.ArmorBreak ? Ice :
                effect.Kind == EffectKind.Leak ? Pink : Gold;
            float spread = effect.Kind == EffectKind.ArmorBreak ? 42 :
                effect.Kind == EffectKind.Defeat ? 28 : 12;
            for (int i = 0; i < 5; i++)
            {
                float angle = i * 1.257f;
                float travel = 4 + spread * progress;
                Fill(new Rect(x + Mathf.Cos(angle) * travel, y + Mathf.Sin(angle) * travel, 5, 3),
                    Tint(color, alpha), 1);
            }
            if (effect.Kind == EffectKind.ArmorBreak)
                Label(new Rect(x - 43, y - 36 - progress * 15, 86, 28), "破甲", 19,
                    Tint(Ice, alpha), TextAnchor.MiddleCenter);
        }

        void DrawTurret(float x, float y)
        {
            Image(new Rect(x - 40, y - 26, 80, 62), glow, Tint(Ice, .37f));
            Fill(new Rect(x - 6, y - 26, 12, 22), Ice, 4);
            Fill(new Rect(x - 23, y - 14, 46, 29), Night, 10);
            Fill(new Rect(x - 20, y - 11, 40, 23), Ice, 8);
            Fill(new Rect(x - 15, y - 5, 30, 10), new Color32(49, 59, 105, 255), 5);
            Fill(new Rect(x - 9, y - 2, 18, 4), White, 2);
        }

        void DrawHud()
        {
            Label(new Rect(23, 13, 230, 42), "奶龙守线", 34, White);
            Label(new Rect(272, 16, 104, 39), $"00:{Mathf.CeilToInt(Battle.Duration - battle.Time):00}", 28,
                battle.Time > 15 ? Pink : Gold, TextAnchor.MiddleRight);
            for (int i = 0; i < 6; i++)
                Fill(new Rect(24 + i * 19, 63, 14, 8), i < battle.Hearts ? Pink : Grid, 4);
            Label(new Rect(234, 52, 141, 25), $"击破 {battle.Kills:00}", 17, Muted, TextAnchor.MiddleRight);
            Fill(new Rect(23, 85, 354, 5), Grid, 3);
            if (battle.Time > 0)
                Fill(new Rect(23, 85, 354 * battle.Time / Battle.Duration, 5), Gold, 3);
            if (started && !battle.Ended)
            {
                string hint = battle.Time < 2.9f ? "左右拖动 · 自动射击" :
                    battle.Time < 5.7f ? "瞄准发亮的爆裂奶龙" :
                    battle.Time < 8.25f ? "换到左侧 · 打碎装甲" :
                    battle.Time < 11f ? "换到右侧 · 再炸一队" : "";
                Label(new Rect(12, height - 52, 376, 34), hint, 16, Muted, TextAnchor.MiddleCenter);
            }
        }

        void DrawOverlay()
        {
            Fill(new Rect(0, 101, Width, height - 101), Tint(Night, .75f));
            float y = height * .5f - 142;
            Fill(new Rect(22, y, 356, 309), Night, 24);
            Fill(new Rect(23, y + 1, 354, 306), Back, 23);
            for (int i = 0; i < 3; i++)
            {
                float x = 53 + i * 98;
                Image(new Rect(x - 7, y + 18, 104, 98), glow, Tint(i == 1 ? Ice : Gold, .28f));
                Image(new Rect(x, y + 14 + (i == 1 ? 3 : 9), 97, 97), i == 0 ? scout : i == 1 ? armor : core,
                    Color.white);
            }
            string title = !started ? "守住二十秒" : battle.Hearts > 0 ? "防线守住了" : "防线失守";
            Label(new Rect(35, y + 117, 330, 48), title, 34, White, TextAnchor.MiddleCenter);
            string info = !started ? "击破爆裂奶龙，引爆附近怪群" :
                $"击破 {battle.Kills} · 最大连爆 {battle.LargestBlast}";
            Label(new Rect(34, y + 173, 332, 33), info, 16, Muted, TextAnchor.MiddleCenter);
            var button = new Rect(49, y + 230, 302, 52);
            Fill(button, Gold, 13);
            if (GUI.Button(button, GUIContent.none, GUIStyle.none))
            {
                battle.Reset();
                aim = flash = 0;
                lastBlasts = lastArmor = 0;
                lastHearts = battle.Hearts;
                started = true;
            }
            Label(button, started ? "再来一局" : "开始守线", 23, Night, TextAnchor.MiddleCenter);
        }

        void Label(Rect rect, string text, int size, Color color, TextAnchor anchor = TextAnchor.MiddleLeft)
        {
            int key = size * 10 + (int)anchor;
            if (!labels.TryGetValue(key, out GUIStyle style))
            {
                style = new GUIStyle(GUI.skin.label) { fontSize = size, alignment = anchor, clipping = TextClipping.Clip };
                if (font != null) style.font = font;
                labels.Add(key, style);
            }
            style.normal.textColor = color;
            GUI.Label(rect, text, style);
        }

        static Color Tint(Color color, float alpha) => new Color(color.r, color.g, color.b, alpha);

        static void Fill(Rect rect, Color color, float radius = 0)
        {
            GUI.DrawTexture(rect, Texture2D.whiteTexture, ScaleMode.StretchToFill, true, 0, color, 0, radius);
        }

        static void Image(Rect rect, Texture2D texture, Color color)
        {
            if (texture == null) return;
            GUI.DrawTexture(rect, texture, ScaleMode.StretchToFill, true, 0, color, 0, 0);
        }

        static Texture2D MakeGlow()
        {
            const int size = 64;
            var texture = new Texture2D(size, size, TextureFormat.RGBA32, false);
            for (int y = 0; y < size; y++)
            for (int x = 0; x < size; x++)
            {
                float radius = new Vector2(x - 31.5f, y - 31.5f).magnitude / 31.5f;
                texture.SetPixel(x, y, Tint(Color.white, Mathf.Pow(Mathf.Clamp01(1 - radius), 1.4f)));
            }
            texture.Apply(false, true);
            return texture;
        }

        static AudioClip MakeSound(string label, float duration, float high, float low, float level)
        {
            const int sampleRate = 22050;
            var samples = new float[(int)(sampleRate * duration)];
            float phase = 0;
            for (int i = 0; i < samples.Length; i++)
            {
                float t = (float)i / samples.Length;
                phase += Mathf.Lerp(high, low, t) * (Mathf.PI * 2 / sampleRate);
                float envelope = Mathf.Min(1, t * 85) * Mathf.Pow(1 - t, 2);
                samples[i] = (Mathf.Sin(phase) + .21f * Mathf.Sin(phase * 3.3f)) * envelope * level;
            }
            AudioClip clip = AudioClip.Create(label, samples.Length, 1, sampleRate, false);
            clip.SetData(samples, 0);
            return clip;
        }
    }
}
