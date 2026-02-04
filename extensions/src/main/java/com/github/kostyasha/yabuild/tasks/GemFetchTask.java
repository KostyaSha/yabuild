package com.github.kostyasha.yabuild.tasks;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.utils.ArchiveUtils;
import org.apache.commons.io.FileUtils;
import org.apache.hc.client5.http.ClientProtocolException;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.auth.CredentialsProviderBuilder;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.message.StatusLine;

import java.io.File;
import java.io.IOException;
import java.io.Serial;
import java.io.Serializable;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

@Task
public class GemFetchTask extends AbstractTask {
    private static final String GEM_EXTENSION = ".gem";
    private static final String DATA_ARCHIVE = "data.tar.gz";

    @Input
    String repoUrl;

    @Input
    List<String> gems;

    @Input(serializable = false, ignoreChangeStatus = true)
    String password;

    @Input(serializable = false, ignoreChangeStatus = true)
    String user;

    @Output
    List<GemDir> gemDirs;

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        gemDirs = new ArrayList<>();
        for (final String gem : gems) {
            if (gem.startsWith("=")) {
                String gemWithVersion = gem.substring(1);
                File gemDir = dir(gemWithVersion);
                File gemFile = new File(gemDir, gemWithVersion + GEM_EXTENSION);
                try {
                    download2(gemWithVersion, gemFile);

                    File unTarDir = new File(gemDir, gemWithVersion);
                    unTarDir.mkdirs();
                    ArchiveUtils.gemUnpack(gemFile, unTarDir);
                    File dataArchive = new File(unTarDir, DATA_ARCHIVE);
                    File dataDir = new File(unTarDir, "data");
                    dataDir.mkdirs();
                    ArchiveUtils.unTarGz(dataArchive, dataDir);
                    gemDirs.add(new GemDir(gemWithVersion, dataDir.getAbsolutePath()));
                } catch (URISyntaxException | IOException e) {
                    throw new YABuildException(e);
                }

            } else {
                throw new YABuildException("Gem must be specified with '=${NAME}-version' !");
            }
        }
    }

    private void download2(String gemWithVersion, File file) throws URISyntaxException, IOException, InterruptedException, YABuildException {
        HttpClientBuilder builder = HttpClientBuilder.create();
        builder.disableAutomaticRetries();

        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectionRequestTimeout(30, TimeUnit.SECONDS)
                .setResponseTimeout(1, TimeUnit.MINUTES)
                .build();

        ConnectionConfig connectionConfig = ConnectionConfig.custom()
                .setConnectTimeout(30, TimeUnit.SECONDS)
                .build();

        PoolingHttpClientConnectionManager poolingHttpClientConnectionManager = PoolingHttpClientConnectionManagerBuilder.create()
                .setDefaultConnectionConfig(connectionConfig)
                .build();

        builder.setConnectionManager(poolingHttpClientConnectionManager)
                .setDefaultRequestConfig(requestConfig);

        URI uri = new URI(repoUrl);
        builder.setDefaultCredentialsProvider(CredentialsProviderBuilder.create()
                .add(HttpHost.create(uri), user, password.toCharArray())
                .build()
        );

        try (CloseableHttpClient client = builder.build()) {
            HttpGet httpGet = new HttpGet(getURI(repoUrl, gemWithVersion));
            client.execute(httpGet,  response -> {
                if (response.getCode() >= 300) {
                    throw new ClientProtocolException(String.valueOf(new StatusLine(response)));
                }
                final HttpEntity responseEntity = response.getEntity();
                if (responseEntity == null) {
                    return null;
                }

                FileUtils.copyInputStreamToFile(response.getEntity().getContent(), file);
                return null;
            });
        }
    }

    private URI getURI(final String repoUrl, final String gemWithVersion) throws URISyntaxException {
        String gemUrl = repoUrl + "/gems/" + gemWithVersion + GEM_EXTENSION;
        return new URI(gemUrl);
    }

    /**
     * TODO add Changed interface for Product and GemDir so can check for change.
     *
     */
    public static class GemDir implements Serializable {
        @Serial
        private static final long serialVersionUID = 1L;

        String path;
        String gem;

        public GemDir(String gem, String path) {
            this.gem = gem;
            this.path = path;
        }

        @Override
        public boolean equals(Object o) {
            if (o == null || getClass() != o.getClass()) return false;
            GemDir gemDir = (GemDir) o;
            return Objects.equals(gem, gemDir.gem);
        }

        @Override
        public int hashCode() {
            return Objects.hashCode(gem);
        }
    }
}
