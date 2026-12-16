package com.fatorius.duinocoinminer.tcp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.fail;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class NodeProviderTest {
    private static final NodeProvider.Listener SILENT = new NodeProvider.Listener() {
        @Override public void onNodeChanged(MiningNode node) { }
        @Override public void onNodeListError(String message) { }
    };

    @Test
    public void readsTheNodeFromAGetPoolResponse() throws Exception {
        MiningNode node = NodeProvider.parseNode(new JSONObject(
                "{\"ip\":\"92.246.129.145\",\"name\":\"gubiani-sa-node-1\",\"port\":5089,\"region\":\"SA\",\"server\":\"master2\",\"success\":true}"));

        assertEquals("gubiani-sa-node-1", node.name);
        assertEquals("92.246.129.145", node.ip);
        assertEquals(5089, node.port);
    }

    @Test
    public void unsuccessfulResponseCarriesTheServerMessage() throws Exception {
        try {
            NodeProvider.parseNode(new JSONObject("{\"success\":false,\"message\":\"Too many requests\"}"));
            fail("expected an error");
        }
        catch (JSONException e) {
            assertEquals("Too many requests", e.getMessage());
        }
    }

    @Test
    public void threadsFollowANodeAnotherThreadAlreadyReplaced() throws Exception {
        MiningNode current = new MiningNode("current", "10.0.0.1", 1);
        NodeProvider provider = new NodeProvider(current, SILENT);

        // A thread that failed on an older node gets the current one, without fetching the node list.
        MiningNode olderNode = new MiningNode("older", "10.0.0.2", 2);
        assertSame(current, provider.replace(olderNode));
        assertSame(current, provider.current());
    }
}
