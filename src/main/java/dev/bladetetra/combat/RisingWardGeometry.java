package dev.bladetetra.combat;

/** Shared dimensions and swept volume for the Rising Ward, in grounded owner-relative coordinates. */
public final class RisingWardGeometry {
    public static final double REAR = -1.25D;
    public static final double FRONT = 6.0D;
    public static final double HALF_WIDTH = 1.15D;
    public static final double HEIGHT = 2.6D;
    public static final int TRAVEL_TICKS = 7;
    public static final int OPEN_TICKS = TRAVEL_TICKS + 5;
    public static final int ACTIVE_TICKS = 100;
    public static final int TOTAL_TICKS = OPEN_TICKS + ACTIVE_TICKS;
    private static final double REAR_TICKS = 2.0D;
    private static final double EPS = 1.0e-7D;

    private RisingWardGeometry() {}

    public static double bladeFront(double age) {
        return FRONT * clamp01(age / TRAVEL_TICKS);
    }

    public static double openedRear(double age) {
        return REAR * clamp01(age / REAR_TICKS);
    }

    public static double widthAt(double z, double age) {
        if (z < REAR || z > FRONT) return 0.0D;
        double arrival = z < 0 ? REAR_TICKS * z / REAR : TRAVEL_TICKS * z / FRONT;
        double t = clamp01((age - arrival) / (OPEN_TICKS - TRAVEL_TICKS));
        return HALF_WIDTH * t * t * (3.0D - 2.0D * t);
    }

    private static double clamp01(double val) {
        return Math.max(0.0D, Math.min(1.0D, val));
    }

    record Point(double x, double y, double z) {
        Point lerp(Point to, double t) {
            return new Point(x + (to.x - x) * t, y + (to.y - y) * t, z + (to.z - z) * t);
        }
    }

    record Frame(double sinYaw, double cosYaw) {
        static Frame ofDegrees(float yaw) {
            double radians = Math.toRadians(yaw);
            return new Frame(Math.sin(radians), Math.cos(radians));
        }

        Point local(double dx, double dy, double dz) {
            return new Point(dx * cosYaw + dz * sinYaw, dy, dz * cosYaw - dx * sinYaw);
        }

        Point world(Point point) {
            return new Point(point.x * cosYaw - point.z * sinYaw, point.y,
                    point.x * sinYaw + point.z * cosYaw);
        }

        Volume volume(double xHalf, double zHalf, double bodyHeight) {
            double lateral = Math.abs(cosYaw) * xHalf + Math.abs(sinYaw) * zHalf;
            double forward = Math.abs(sinYaw) * xHalf + Math.abs(cosYaw) * zHalf;
            return new Volume(-HALF_WIDTH - lateral, HALF_WIDTH + lateral, -bodyHeight, HEIGHT,
                    REAR - forward, FRONT + forward);
        }
        /** Inscribed local slab: during the brief opener never repel beyond the painted edges. */
        Volume openedVolume(double xHalf, double zHalf, double bodyHeight, double sampleZ, double age) {
            if (age >= OPEN_TICKS) return volume(xHalf, zHalf, bodyHeight);
            double lateral = Math.abs(cosYaw) * xHalf + Math.abs(sinYaw) * zHalf;
            double forward = Math.abs(sinYaw) * xHalf + Math.abs(cosYaw) * zHalf;
            double back = openedRear(age);
            double front = bladeFront(age);
            if (front - back < EPS || sampleZ < back - forward || sampleZ > front + forward) return null;
            double width = widthAt(Math.max(back, Math.min(front, sampleZ)), age);
            if (width < EPS) return null;
            return new Volume(-width - lateral, width + lateral, -bodyHeight, HEIGHT, back - forward, front + forward);
        }

    }

    enum Face {
        LEFT, RIGHT, BOTTOM, TOP, BACK, FRONT
    }

    record Crossing(double t, Face face, Point contact) {}

    record Volume(double left, double right, double bottom, double top, double back, double front) {
        boolean contains(Point point) {
            return point.x > left + EPS && point.x < right - EPS
                    && point.y > bottom + EPS && point.y < top - EPS
                    && point.z > back + EPS && point.z < front - EPS;
        }

        Crossing crossing(Point start, Point end) {
            if (contains(start)) {
                return new Crossing(0.0D, null, start);
            }
            if (Math.max(start.x, end.x) <= left || Math.min(start.x, end.x) >= right
                    || Math.max(start.y, end.y) <= bottom || Math.min(start.y, end.y) >= top
                    || Math.max(start.z, end.z) <= back || Math.min(start.z, end.z) >= front) {
                return null;
            }
            double[] origins = {start.x, start.y, start.z};
            double[] stops = {end.x, end.y, end.z};
            double[] low = {left, bottom, back};
            double[] high = {right, top, front};
            Face[] nearFaces = {Face.LEFT, Face.BOTTOM, Face.BACK};
            Face[] farFaces = {Face.RIGHT, Face.TOP, Face.FRONT};
            double enters = 0.0D;
            double leaves = 1.0D;
            Face entry = null;
            for (int i = 0; i < origins.length; i++) {
                double speed = stops[i] - origins[i];
                if (Math.abs(speed) < EPS) {
                    if (origins[i] <= low[i] + EPS || origins[i] >= high[i] - EPS) {
                        return null;
                    }
                    continue;
                }
                boolean positive = speed > 0.0D;
                double a = ((positive ? low[i] : high[i]) - origins[i]) / speed;
                double b = ((positive ? high[i] : low[i]) - origins[i]) / speed;
                if (a >= enters) {
                    enters = a;
                    entry = positive ? nearFaces[i] : farFaces[i];
                }
                leaves = Math.min(leaves, b);
                // An exactly tangent segment does not cross the volume.
                if (leaves - enters < EPS) {
                    return null;
                }
            }
            return entry == null ? null : new Crossing(enters, entry, start.lerp(end, enters));
        }

        double distanceTo(Face face, Point point) {
            return switch (face) {
                case LEFT -> Math.abs(point.x - left);
                case RIGHT -> Math.abs(point.x - right);
                case BOTTOM -> Math.abs(point.y - bottom);
                case TOP -> Math.abs(point.y - top);
                case BACK -> Math.abs(point.z - back);
                case FRONT -> Math.abs(point.z - front);
            };
        }

        Point justOutside(Face face, Point point, double gap) {
            return switch (face) {
                case LEFT -> new Point(left - gap, point.y, point.z);
                case RIGHT -> new Point(right + gap, point.y, point.z);
                case BOTTOM -> new Point(point.x, bottom - gap, point.z);
                case TOP -> new Point(point.x, top + gap, point.z);
                case BACK -> new Point(point.x, point.y, back - gap);
                case FRONT -> new Point(point.x, point.y, front + gap);
            };
        }
    }

    static long rankCost(long rankCapacity) {
        if (rankCapacity <= 0) return 0;
        return rankCapacity / 20 * 3 + ((rankCapacity % 20) * 3 + 19) / 20;
    }
}
