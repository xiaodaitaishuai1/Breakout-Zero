using System.Collections.Generic;
using UnityEngine;

namespace NeonDash
{
    public sealed partial class DragonDefense : MonoBehaviour
    {
        const float Width = 400;
        const float LaneScale = 167;
        const float FieldTop = 110;
        static readonly Rect PauseBounds = new Rect(332, 15, 44, 29);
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
        bool pressingPause;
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
            LoadProgress();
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
            if (Input.GetKeyDown(KeyCode.Escape)) HandleBack();
            if (page != ScreenPage.Battle || paused || battle.Choosing || battle.Ended) return;

            if (Input.touchCount > 0)
            {
                Touch touch = Input.GetTouch(0);
                if (touch.phase == TouchPhase.Began) pressingPause = IsPauseAt(touch.position);
                if (!pressingPause) aim = AimAt(touch.position.x);
            }
            else if (Input.GetMouseButton(0))
            {
                if (Input.GetMouseButtonDown(0)) pressingPause = IsPauseAt(Input.mousePosition);
                if (!pressingPause) aim = AimAt(Input.mousePosition.x);
            }
            else if (Input.GetKey(KeyCode.LeftArrow) || Input.GetKey(KeyCode.A)) aim = -.86f;
            else if (Input.GetKey(KeyCode.RightArrow) || Input.GetKey(KeyCode.D)) aim = .86f;
            else pressingPause = false;

            int previousKills = battle.Kills;
            battle.Step(Time.unscaledDeltaTime, aim);
            if (battle.Ended) RecordResult();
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
        bool IsPauseAt(Vector2 position) => PauseBounds.Contains(new Vector2(
            (position.x - offsetX) / scale, (Screen.height - offsetY - position.y) / scale));
        float FieldHeight => height - FieldTop - 79;
        float X(float lane) => 200 + lane * LaneScale;
        float Y(float progress) => FieldTop + progress * FieldHeight;

        void OnGUI()
        {
            if (scale <= 0) return;
            Fill(new Rect(0, 0, Screen.width, Screen.height), Night);
            GUI.matrix = Matrix4x4.TRS(new Vector3(offsetX, offsetY, 0), Quaternion.identity,
                new Vector3(scale, scale, 1));
            if (page == ScreenPage.Battle)
            {
                DrawField();
                DrawHud();
                DrawBattleOverlay();
            }
            else DrawMenu();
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

            foreach (Strike attack in battle.Attacks) DrawStrike(attack, line);
            foreach (Gate gate in battle.Gates) DrawGate(gate);
            if (Event.current.type == EventType.Repaint)
            {
                foreach (Shot shot in battle.Shots)
                    Fill(new Rect(X(shot.X) - 2, Y(shot.Y) - 10, 4, 21), shot.Remaining > 1 ? Gold : Ice, 2);
                foreach (Dragon enemy in battle.Enemies)
                    if (enemy.Hp > 0) DrawDragon(enemy);
            }
            foreach (Effect effect in battle.Effects) DrawEffect(effect);
            for (int i = 0; i < battle.Drones; i++)
                DrawTurret(X(battle.Muzzle(i)), line + 18 + (i % 2) * 4, battle.Drones == 1 ? 1 : .66f);
            if (flash > 0) Fill(field, Tint(Gold, flash * .12f), 22);
        }

        void DrawDragon(Dragon enemy)
        {
            float x = X(enemy.X);
            float y = Y(enemy.Y);
            bool small = enemy.Kind == DragonKind.Scout || enemy.Kind == DragonKind.Runner;
            float size = enemy.Kind == DragonKind.Boss ? 122 : enemy.Kind == DragonKind.Elite ? 82 : small ? 48 : 74;
            float bounce = Mathf.Abs(Mathf.Sin(battle.Time * (small ? 13 : 9) + enemy.X * 13)) *
                (small ? 5 : 3);
            y -= bounce;
            var sprite = enemy.Kind == DragonKind.Core || enemy.Kind == DragonKind.Boss ? core :
                enemy.Armor > 0 || enemy.Kind == DragonKind.Shooter ? armor : scout;
            if (enemy.Kind == DragonKind.Core || enemy.Kind == DragonKind.Boss)
            {
                float pulse = .34f + .17f * Mathf.Sin(battle.Time * 11);
                Image(new Rect(x - 53, y - 42, 106, 96), glow, Tint(Gold, pulse));
            }
            if (enemy.HitFlash > 0)
            {
                x += Mathf.Sin(enemy.HitFlash * 180) * 3;
                y -= enemy.HitFlash * 30;
            }
            Color tint = enemy.Frozen > 0 ? new Color32(176, 227, 255, 255) :
                enemy.Kind == DragonKind.Runner ? new Color32(255, 178, 145, 255) : Color.white;
            Image(new Rect(x - size / 2, y - size * .58f, size, size), sprite, tint);
            if (!small)
            {
                Color bar = enemy.Kind == DragonKind.Core ? Gold : enemy.Armor > 0 ? Ice : Pink;
                float progress = enemy.Armor > 0 ? enemy.Armor / enemy.MaxArmor : enemy.Hp / enemy.MaxHp;
                float width = enemy.Kind == DragonKind.Boss ? 98 : 42;
                float top = y - size * .55f;
                Fill(new Rect(x - width / 2, top, width, 5), Night, 3);
                Fill(new Rect(x - width / 2 + 1, top + 1, (width - 2) * progress, 3), bar, 2);
                if (enemy.Kind == DragonKind.Boss || enemy.Kind == DragonKind.Shooter)
                    Label(new Rect(x - 44, top - 20, 88, 18), enemy.Kind == DragonKind.Boss ? "首领" : "远程",
                        13, Pink, TextAnchor.MiddleCenter);
            }
        }

        void DrawGate(Gate gate)
        {
            float x = X(gate.X);
            float y = Y(gate.Y);
            float half = LaneScale * Battle.GateRadius;
            Fill(new Rect(x - half - 4, y - 17, half * 2 + 8, 34), Tint(Ice, .24f), 9);
            Fill(new Rect(x - half, y - 15, half * 2, 30), new Color32(37, 79, 124, 246), 7);
            Label(new Rect(x - half, y - 14, half * 2, 19), gate.Kind == GateKind.Damage ? "伤害门" : "增援门",
                12, White, TextAnchor.MiddleCenter);
            Fill(new Rect(x - half + 5, y + 7, half * 2 - 10, 4), Tint(Ice, .32f), 2);
            Fill(new Rect(x - half + 5, y + 7, (half * 2 - 10) * gate.Progress, 4), Ice, 2);
        }

        void DrawStrike(Strike attack, float defenseLine)
        {
            float x = X(attack.X);
            float alpha = Mathf.Lerp(.20f, .65f, Mathf.Clamp01(1 - attack.Remaining));
            Line(new Vector2(X(attack.FromX), Y(attack.Y)), new Vector2(x, defenseLine), Tint(Pink, alpha), 2);
            float width = attack.Radius * LaneScale * 2;
            Fill(new Rect(x - width / 2, defenseLine - 10, width, 21), Tint(Pink, alpha), 5);
        }

        void DrawEffect(Effect effect)
        {
            float x = X(effect.X);
            float y = Y(effect.Y);
            float progress = effect.Age / .8f;
            float alpha = 1 - progress;
            if (effect.Kind == EffectKind.Gate)
            {
                string title = effect.Gate == GateKind.Damage ? "伤害" : "增援";
                Label(new Rect(x - 67, y - 30 - progress * 20, 134, 26), $"{title} +{effect.Reward:0.00}",
                    16, Tint(Ice, alpha), TextAnchor.MiddleCenter);
                return;
            }
            if (effect.Kind == EffectKind.Lightning)
            {
                var start = new Vector2(x, y);
                var end = new Vector2(X(effect.X2), Y(effect.Y2));
                var bend = Vector2.Lerp(start, end, .52f) + new Vector2(5, -6);
                Line(start, bend, Tint(Ice, alpha), 3);
                Line(bend, end, Tint(White, alpha), 2);
                return;
            }
            if (effect.Kind == EffectKind.Shockwave)
            {
                float radius = Mathf.Lerp(15, 68, progress);
                Image(new Rect(x - radius, y - radius, 2 * radius, 2 * radius), glow, Tint(Ice, alpha * .85f));
                return;
            }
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

        static void Line(Vector2 start, Vector2 end, Color color, float thickness)
        {
            if (Event.current.type != EventType.Repaint) return;
            Matrix4x4 before = GUI.matrix;
            Vector2 delta = end - start;
            GUIUtility.RotateAroundPivot(Mathf.Atan2(delta.y, delta.x) * Mathf.Rad2Deg, start);
            Fill(new Rect(start.x, start.y - thickness / 2, delta.magnitude, thickness), color);
            GUI.matrix = before;
        }

        void DrawTurret(float x, float y, float size)
        {
            Image(TurretRect(x, y, size, -40, -26, 80, 62), glow, Tint(Ice, .37f));
            Fill(TurretRect(x, y, size, -6, -26, 12, 22), Ice, 4);
            Fill(TurretRect(x, y, size, -23, -14, 46, 29), Night, 10 * size);
            Fill(TurretRect(x, y, size, -20, -11, 40, 23), Ice, 8 * size);
            Fill(TurretRect(x, y, size, -15, -5, 30, 10), new Color32(49, 59, 105, 255), 5 * size);
            Fill(TurretRect(x, y, size, -9, -2, 18, 4), White, 2 * size);
        }

        static Rect TurretRect(float x, float y, float scale, float left, float top, float width, float height) =>
            new Rect(x + left * scale, y + top * scale, width * scale, height * scale);

        void DrawHud()
        {
            string stage = StageDefinition.All[currentStage].Name;
            Label(new Rect(23, 12, 217, 36), stage, 27, White);
            int seconds = Mathf.CeilToInt(Battle.Duration - battle.Time);
            Label(new Rect(248, 15, 76, 30), $"{seconds / 60:00}:{seconds % 60:00}", 23,
                seconds <= 20 ? Pink : Gold, TextAnchor.MiddleRight);
            DrawPauseButton(PauseBounds);
            for (int i = 0; i < battle.MaxHearts; i++)
                Fill(new Rect(24 + i * 15, 60, 11, 7), i < battle.Hearts ? Pink : Grid, 4);
            Label(new Rect(208, 50, 169, 25),
                $"第 {battle.Wave}/{Battle.WaveCount} 波   击破 {battle.Kills}", 15, Muted, TextAnchor.MiddleRight);
            Fill(new Rect(23, 85, 354, 5), Grid, 3);
            if (battle.WaveProgress > 0)
                Fill(new Rect(23, 85, 354 * battle.WaveProgress, 5), Gold, 3);
            if (!battle.Ended)
            {
                string hint = currentStage == 0 && battle.Time < 3 ? "左右拖动 · 自动射击" :
                    currentStage == 0 && battle.Time < 5 ? "瞄准发亮的爆裂奶龙" :
                    currentStage == 0 && battle.Time < 10 ? "射击蓝门 · 充能领强化" :
                    $"火力 {battle.Damage:0.00}   攻速 {battle.FireRate:0.0}   炮台 {battle.Drones}";
                Label(new Rect(12, height - 52, 376, 34), hint, 16, Muted, TextAnchor.MiddleCenter);
            }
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
