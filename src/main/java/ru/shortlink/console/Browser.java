package ru.shortlink.console;

import java.io.IOException;
import java.net.URI;

public interface Browser {

    void open(URI uri) throws IOException;
}
