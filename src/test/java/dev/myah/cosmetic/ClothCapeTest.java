package dev.myah.cosmetic;

import com.google.gson.Gson;
import dev.myah.config.MyahConfig;
import java.util.Random;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ClothCapeTest {
    @Test public void shoulderStaysPinnedAndSegmentsKeepTheirLengthDuringMotion() {
        ClothCapeSimulation simulation = new ClothCapeSimulation();
        Random random = new Random(4L);
        for (int tick = 0; tick < 500; tick++) {
            simulation.step(random.nextDouble() - .3D, random.nextDouble() - .5D,
                random.nextDouble() - .5D, random.nextDouble() * 40D - 20D);
            for (int axis = 0; axis < 3; axis++) assertEquals(0F, simulation.coordinate(0, axis, 1F), 0F);
            for (int node = 1; node <= ClothCapeSimulation.SEGMENTS; node++) {
                double squared = 0D;
                for (int axis = 0; axis < 3; axis++) {
                    float value = simulation.coordinate(node, axis, 1F);
                    assertTrue(Float.isFinite(value));
                    double difference = value - simulation.coordinate(node - 1, axis, 1F);
                    squared += difference * difference;
                }
                assertEquals(1D, Math.sqrt(squared), .00001D);
                assertTrue(simulation.coordinate(node, 2, 1F) <= .00001F);
                assertTrue(simulation.coordinate(node, 1, 1F) >= -.00001F);
            }
        }
    }

    @Test public void runningBendsTheTailBackAndTurningMovesItSideways() {
        ClothCapeSimulation running = new ClothCapeSimulation(), left = new ClothCapeSimulation(), right = new ClothCapeSimulation();
        for (int tick = 0; tick < 80; tick++) {
            running.step(.3D, 0D, 0D, 0D);
            left.step(.3D, 0D, 0D, -8D);
            right.step(.3D, 0D, 0D, 8D);
        }
        int tail = ClothCapeSimulation.SEGMENTS;
        assertTrue(running.coordinate(tail, 2, 1F) < -2F);
        assertTrue(running.coordinate(tail, 1, 1F) < 16F);
        assertTrue(left.coordinate(tail, 0, 1F) > 0F);
        assertTrue(right.coordinate(tail, 0, 1F) < 0F);
    }

    @Test public void renderingInterpolatesWithoutChangingSimulationAtDifferentFrameRates() {
        ClothCapeSimulation simulation = new ClothCapeSimulation();
        simulation.step(.4D, .1D, 0D, 12D);
        float before = simulation.coordinate(16, 2, 0F), after = simulation.coordinate(16, 2, 1F);
        assertEquals((before + after) / 2F, simulation.coordinate(16, 2, .5F), .00001F);
        ClothCapeMesh mesh = new ClothCapeMesh();
        for (int frame = 0; frame < 144; frame++) mesh.build(simulation, frame / 144F);
        assertEquals(before, simulation.coordinate(16, 2, 0F), 0F);
        assertEquals(after, simulation.coordinate(16, 2, 1F), 0F);
    }

    @Test public void resetAndInvalidMotionRestoreASafeStraightCape() {
        ClothCapeSimulation simulation = new ClothCapeSimulation();
        for (int tick = 0; tick < 80; tick++) simulation.step(.4D, .3D, .1D, 8D);
        simulation.reset();
        assertEquals(16F, simulation.coordinate(16, 1, 1F), 0F);
        assertEquals(0F, simulation.coordinate(16, 2, 0F), 0F);
        simulation.step(Double.NaN, 0D, 0D, 0D);
        assertEquals(16F, simulation.coordinate(16, 1, 1F), 0F);
        assertTrue(Float.isFinite(simulation.coordinate(16, 1, Float.NaN)));
    }

    @Test public void meshHasBothSidesAndEdgesWithFiniteNormalsAndCapeAtlasUvs() {
        ClothCapeSimulation simulation = new ClothCapeSimulation();
        for (int tick = 0; tick < 80; tick++) simulation.step(.4D, .1D, 0D, 4D);
        ClothCapeMesh mesh = new ClothCapeMesh(); mesh.build(simulation, .5F);
        assertEquals(672, mesh.vertexCount());
        for (int vertex = 0; vertex < mesh.vertexCount(); vertex++) {
            for (int component = 0; component < 8; component++) assertTrue(Float.isFinite(mesh.value(vertex, component)));
            assertTrue(mesh.value(vertex, 3) >= 0F && mesh.value(vertex, 3) <= 22F / 64F);
            assertTrue(mesh.value(vertex, 4) >= 0F && mesh.value(vertex, 4) <= 17F / 32F);
            double nx = mesh.value(vertex, 5), ny = mesh.value(vertex, 6), nz = mesh.value(vertex, 7);
            assertEquals(1D, Math.sqrt(nx * nx + ny * ny + nz * nz), .00001D);
        }
        assertTrue(mesh.value(0, 3) < 12F / 64F);
        assertTrue(mesh.value(4, 3) >= 12F / 64F);
    }

    @Test public void neighboringMeshStripsSharePositionsAndTextureCoordinatesWithoutGaps() {
        ClothCapeSimulation simulation = new ClothCapeSimulation();
        for (int tick = 0; tick < 70; tick++) simulation.step(.3D, -.1D, .1D, 10D);
        ClothCapeMesh mesh = new ClothCapeMesh(); mesh.build(simulation, .7F);
        // Each cell contains four outward vertices followed by four inward vertices.
        for (int component = 0; component < 5; component++) {
            assertEquals(mesh.value(1, component), mesh.value(40, component), 0F);
            assertEquals(mesh.value(2, component), mesh.value(9, component), 0F);
        }
    }

    @Test public void clothPreferenceIsOptInAndPersistsAcrossConfigReloads() {
        Gson gson = new Gson();
        MyahConfig old = gson.fromJson("{\"cosmetics\":{\"enabled\":true,\"capeSource\":\"Account\"}}", MyahConfig.class);
        old.migrate(); assertFalse(old.cosmetics.clothCapes);
        old.cosmetics.clothCapes = true;
        MyahConfig reloaded = gson.fromJson(gson.toJson(old), MyahConfig.class);
        reloaded.migrate(); assertTrue(reloaded.cosmetics.clothCapes);
        assertEquals("Account", reloaded.cosmetics.capeSource);
    }
}
