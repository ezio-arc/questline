package io.github.ezio4518.questline.core.connect

/** Every service that the app can read, in the order in which the settings show them. */
fun connectors(web: Web): List<Connector> = listOf(JiraConnector(web), GitHubConnector(web))
