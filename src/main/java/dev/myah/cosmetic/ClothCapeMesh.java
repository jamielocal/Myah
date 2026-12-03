package dev.myah.cosmetic;

/** Continuous, closed cape mesh using the standard 64x32 cape atlas, including back and edge faces. */
public final class ClothCapeMesh {
    private static final int COLUMNS = 4;
    private static final int STRIDE = 8;
    private final float[] grid = new float[(ClothCapeSimulation.SEGMENTS + 1) * (COLUMNS + 1) * 3];
    private final float[] vertices = new float[(ClothCapeSimulation.SEGMENTS * COLUMNS * 2
        + ClothCapeSimulation.SEGMENTS * 2 + COLUMNS * 2) * 4 * STRIDE];
    private int size;

    public void build(ClothCapeSimulation simulation, float partialTicks) {
        size = 0;
        for (int row = 0; row <= ClothCapeSimulation.SEGMENTS; row++) {
            float depth = row / (float) ClothCapeSimulation.SEGMENTS;
            for (int column = 0; column <= COLUMNS; column++) {
                int point = point(row, column) * 3;
                grid[point] = simulation.coordinate(row, 0, partialTicks) + column * 10F / COLUMNS - 5F;
                grid[point + 1] = simulation.coordinate(row, 1, partialTicks);
                float ripple = (float) (Math.sin(simulation.time(partialTicks) * .16F - row * .65F + column * 1.2F) - 1D)
                    * .10F * depth * depth;
                grid[point + 2] = simulation.coordinate(row, 2, partialTicks) + ripple;
            }
        }
        for (int row = 0; row < ClothCapeSimulation.SEGMENTS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                int a = point(row, column), b = point(row + 1, column);
                int c = point(row + 1, column + 1), d = point(row, column + 1);
                float u = column * 10F / COLUMNS;
                quad(a, b, c, d, -1F, -1F, -1F, -1F, 1F + u, 1F + row, 1F + u + 10F / COLUMNS, 2F + row);
                float backU = 12F + (COLUMNS - column - 1) * 10F / COLUMNS;
                quad(d, c, b, a, 0F, 0F, 0F, 0F, backU, 1F + row, backU + 10F / COLUMNS, 2F + row);
            }
            int leftTop = point(row, 0), leftBottom = point(row + 1, 0);
            quad(leftTop, leftBottom, leftBottom, leftTop, 0F, 0F, -1F, -1F, 0F, 1F + row, 1F, 2F + row);
            int rightTop = point(row, COLUMNS), rightBottom = point(row + 1, COLUMNS);
            quad(rightTop, rightBottom, rightBottom, rightTop, -1F, -1F, 0F, 0F, 11F, 1F + row, 12F, 2F + row);
        }
        for (int column = 0; column < COLUMNS; column++) {
            int left = point(0, column), right = point(0, column + 1);
            float u = column * 10F / COLUMNS;
            quad(left, left, right, right, 0F, -1F, -1F, 0F, 1F + u, 0F, 1F + u + 10F / COLUMNS, 1F);
            left = point(ClothCapeSimulation.SEGMENTS, column);
            right = point(ClothCapeSimulation.SEGMENTS, column + 1);
            quad(left, left, right, right, -1F, 0F, 0F, -1F, 11F + u, 0F, 11F + u + 10F / COLUMNS, 1F);
        }
    }

    public int vertexCount() { return size / STRIDE; }
    public float value(int vertex, int component) { return vertices[vertex * STRIDE + component]; }

    private int point(int row, int column) { return row * (COLUMNS + 1) + column; }

    private void quad(int a, int b, int c, int d, float za, float zb, float zc, float zd,
                      float u1, float v1, float u2, float v2) {
        float dx = grid[b * 3] - grid[a * 3], dy = grid[b * 3 + 1] - grid[a * 3 + 1];
        float dz = grid[b * 3 + 2] + zb - grid[a * 3 + 2] - za;
        float ex = grid[c * 3] - grid[a * 3], ey = grid[c * 3 + 1] - grid[a * 3 + 1];
        float ez = grid[c * 3 + 2] + zc - grid[a * 3 + 2] - za;
        float nx = dy * ez - dz * ey, ny = dz * ex - dx * ez, nz = dx * ey - dy * ex;
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length < .000001F) { nx = 0F; ny = 0F; nz = -1F; length = 1F; }
        nx /= length; ny /= length; nz /= length;
        vertex(a, za, u1, v1, nx, ny, nz); vertex(b, zb, u1, v2, nx, ny, nz);
        vertex(c, zc, u2, v2, nx, ny, nz); vertex(d, zd, u2, v1, nx, ny, nz);
    }

    private void vertex(int point, float offset, float u, float v, float nx, float ny, float nz) {
        vertices[size++] = grid[point * 3]; vertices[size++] = grid[point * 3 + 1];
        vertices[size++] = grid[point * 3 + 2] + offset;
        vertices[size++] = u / 64F; vertices[size++] = v / 32F;
        vertices[size++] = nx; vertices[size++] = ny; vertices[size++] = nz;
    }
}
