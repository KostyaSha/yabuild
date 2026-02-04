package com.github.kostyasha.yabuild.tasks.maven;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import org.apache.commons.io.IOUtils;
import org.apache.commons.lang3.StringUtils;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.net.http.HttpClient.Redirect;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Task
public class MavenRepoTask extends AbstractTask {

    @Input(required = false)
    public MavenRepo mavenRepo = MavenRepo.MAVEN_CENTRAL;

    @Input
    public List<String> artifacts;

    @Output
    List<Product> out = new ArrayList<>();

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        for (String artifact : artifacts) {
            MavenArtifact mavenArtifact = MavenArtifact.parseLib(artifact);
            try {
                final File file = new File(dir("tmp"), mavenArtifact.getPath());
                file.getParentFile().mkdirs();
                download(mavenArtifact, file);
                out.add(Product.newProduct(file));
            } catch (URISyntaxException | IOException | InterruptedException e) {
                throw new RuntimeException(e);
            }
        }
        out.forEach(this::logln);
    }

    private void download(MavenArtifact artifact, File file) throws URISyntaxException, IOException, InterruptedException, YABuildException {
        HttpClient client = HttpClient.newBuilder()
//                .version(HttpClient.Version.HTTP_1_1)
                .followRedirects(Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(60))
//                .proxy(ProxySelector.of(new InetSocketAddress("proxy. example. com", 80)))
//                .authenticator(Authenticator.getDefault())
                .build();

        final HttpRequest request = HttpRequest.newBuilder()
                .GET()
                .uri(getURI(mavenRepo, artifact))
                .build();

        final HttpResponse<InputStream> response = client.send(request, BodyHandlers.ofInputStream());
        logln(response.statusCode());
        if (response.statusCode() != 200) {
            throw new YABuildException("Wrong status code: " + response.statusCode());
        }
        try (InputStream is = response.body();
             FileOutputStream out = new FileOutputStream(file)) {
            IOUtils.copy(is, out);
        }
    }

    private URI getURI(MavenRepo repo, MavenArtifact artifact) throws URISyntaxException {
        final String s = StringUtils.removeEnd(repo.getUrl(), "/") + "/" + artifact.getPath();

        return new URI(s);
    }
}
