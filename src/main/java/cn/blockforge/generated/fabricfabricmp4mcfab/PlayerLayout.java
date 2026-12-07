package cn.blockforge.generated.fabricfabricmp4mcfab;

/** Shared game-pixel geometry for the live panels and their layout editor. */
record PlayerLayout(int x, int y, int w, int h) {
    enum Panel {
        MAIN(280, 185, 920, 680, 6, 5, DisplayConfig.Anchor.CENTER),
        MINI(70, 25, 300, 90, 4, 4, DisplayConfig.Anchor.TOP_LEFT);

        final int minW, minH, maxW, maxH, marginX, marginY;
        final DisplayConfig.Anchor fallback;

        Panel(int minW, int minH, int maxW, int maxH, int marginX, int marginY, DisplayConfig.Anchor fallback) {
            this.minW = minW; this.minH = minH; this.maxW = maxW; this.maxH = maxH;
            this.marginX = marginX; this.marginY = marginY; this.fallback = fallback;
        }

        private DisplayConfig.Anchor anchor(DisplayConfig config) {
            return DisplayConfig.Anchor.parse(this == MAIN ? config.playerAnchor : config.miniAnchor, fallback);
        }

        PlayerLayout layout(DisplayConfig config, int screenW, int screenH) {
            int w = Math.min(this == MAIN ? config.playerWidth : config.miniWidth, available(screenW, marginX));
            int h = Math.min(this == MAIN ? config.playerHeight : config.miniHeight, available(screenH, marginY));
            var anchor = anchor(config);
            return new PlayerLayout(anchor.x(screenW, w, marginX, this == MAIN ? config.playerOffsetX : config.miniOffsetX),
                    anchor.y(screenH, h, marginY, this == MAIN ? config.playerOffsetY : config.miniOffsetY), w, h);
        }

        void resize(DisplayConfig config, DisplayConfig before, PlayerLayout original, int corner, int dx, int dy, int screenW, int screenH) {
            boolean left = (corner & 1) == 0, top = (corner & 2) == 0;
            int fixedX = left ? original.x + original.w : original.x;
            int fixedY = top ? original.y + original.h : original.y;
            int roomX = left ? fixedX - marginX : screenW - marginX - fixedX;
            int roomY = top ? fixedY - marginY : screenH - marginY - fixedY;
            int w = dimension(original.w, (left ? -dx : dx), minW, Math.min(roomX, maxW));
            int h = dimension(original.h, (top ? -dy : dy), minH, Math.min(roomY, maxH));
            var alignment = anchor(config);
            int x = left ? fixedX - w : fixedX, y = top ? fixedY - h : fixedY;
            if (this == MAIN) {
                config.playerWidth = w == original.w ? before.playerWidth : Math.max(minW, w);
                config.playerHeight = h == original.h ? before.playerHeight : Math.max(minH, h);
                config.playerOffsetX = w == original.w ? before.playerOffsetX : x - alignment.x(screenW, w, marginX, 0);
                config.playerOffsetY = h == original.h ? before.playerOffsetY : y - alignment.y(screenH, h, marginY, 0);
            } else {
                config.miniWidth = w == original.w ? before.miniWidth : Math.max(minW, w);
                config.miniHeight = h == original.h ? before.miniHeight : Math.max(minH, h);
                config.miniOffsetX = w == original.w ? before.miniOffsetX : x - alignment.x(screenW, w, marginX, 0);
                config.miniOffsetY = h == original.h ? before.miniOffsetY : y - alignment.y(screenH, h, marginY, 0);
            }
        }

        void move(DisplayConfig config, DisplayConfig before, PlayerLayout original, int dx, int dy, int screenW, int screenH) {
            var alignment = anchor(before);
            int x = clampPosition(original.x + dx, screenW, original.w, marginX);
            int y = clampPosition(original.y + dy, screenH, original.h, marginY);
            if (this == MAIN) {
                config.playerOffsetX = x == original.x ? before.playerOffsetX : x - alignment.x(screenW, original.w, marginX, 0);
                config.playerOffsetY = y == original.y ? before.playerOffsetY : y - alignment.y(screenH, original.h, marginY, 0);
            } else {
                config.miniOffsetX = x == original.x ? before.miniOffsetX : x - alignment.x(screenW, original.w, marginX, 0);
                config.miniOffsetY = y == original.y ? before.miniOffsetY : y - alignment.y(screenH, original.h, marginY, 0);
            }
        }

        void copyGeometry(DisplayConfig from, DisplayConfig to) {
            if (this == MAIN) {
                to.playerAnchor = from.playerAnchor;
                to.playerWidth = from.playerWidth;
                to.playerHeight = from.playerHeight;
                to.playerOffsetX = from.playerOffsetX;
                to.playerOffsetY = from.playerOffsetY;
            } else {
                to.miniAnchor = from.miniAnchor;
                to.miniWidth = from.miniWidth;
                to.miniHeight = from.miniHeight;
                to.miniOffsetX = from.miniOffsetX;
                to.miniOffsetY = from.miniOffsetY;
            }
        }

        private static int clampPosition(int value, int screen, int size, int margin) {
            int room = Math.max(0, screen - size);
            int inset = Math.min(margin, room / 2);
            return Math.clamp(value, inset, room - inset);
        }

        private static int available(int screen, int margin) { return Math.max(1, screen - 2 * margin); }
        private static int dimension(int start, int delta, int min, int max) {
            // If the screen already caps this dimension below its minimum, keep that
            // dimension intact rather than preview a size that cannot be saved.
            if (start < min) return start;
            return Math.clamp(start + delta, min, Math.max(min, max));
        }
    }
}
