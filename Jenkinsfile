// Order Management System - CI/CD pipeline (declarative)
//
// Agent prerequisites: Docker Engine + Docker Compose v2 plugin, curl, and the
// Jenkins plugins: Pipeline, Docker Pipeline, Git, JUnit, Workspace Cleanup,
// Timestamper, (optional) JaCoCo. Credentials: 'docker-registry-credentials'
// (Username with password). See docs/DEVOPS.md.

pipeline {
    agent any

    options {
        timestamps()
        buildDiscarder(logRotator(numToKeepStr: '20', artifactNumToKeepStr: '5'))
        timeout(time: 45, unit: 'MINUTES')
        disableConcurrentBuilds()
        skipDefaultCheckout(true)
    }

    parameters {
        string(name: 'REGISTRY', defaultValue: 'docker.io/your-org',
               description: 'Docker registry/namespace the images are pushed to')
    }

    environment {
        REGISTRY         = "${params.REGISTRY}"
        BACKEND_IMAGE    = "${params.REGISTRY}/order-management-backend"
        FRONTEND_IMAGE   = "${params.REGISTRY}/order-management-frontend"
        COMPOSE_PROJECT_NAME = 'order-management-system'
        // IMAGE_TAG (BUILD_NUMBER-<short sha>) is computed in the Checkout stage,
        // because the git sha is only known after checkout. It is deliberately
        // not declared here: variables declared in this block are immutable.
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
                script {
                    def shortSha = sh(script: 'git rev-parse --short=7 HEAD', returnStdout: true).trim()
                    env.IMAGE_TAG = "${env.BUILD_NUMBER}-${shortSha}"
                    // GIT_BRANCH is e.g. "origin/main" in plain pipelines, BRANCH_NAME "main" in multibranch
                    env.IS_MAIN = ((env.BRANCH_NAME ?: env.GIT_BRANCH ?: '') ==~ /(origin\/)?main/).toString()
                    currentBuild.displayName = "#${env.BUILD_NUMBER} ${env.IMAGE_TAG}"
                }
                echo "IMAGE_TAG=${env.IMAGE_TAG} IS_MAIN=${env.IS_MAIN}"
            }
        }

        stage('Build & Test') {
            parallel {
                stage('Backend Build & Test') {
                    agent {
                        docker {
                            image 'maven:3.9-eclipse-temurin-25'
                            // .m2 cache in a named volume (works on Linux and Docker Desktop,
                            // which blocks bind mounts of unshared host paths);
                            // docker.sock for Testcontainers. Containers started by Testcontainers
                            // are siblings on the host, so their mapped ports are reached via
                            // host.docker.internal (host-gateway makes that resolve on Linux too).
                            // Runs as root so the socket and /root/.m2 are writable;
                            // ownership of target/ is handed back in post.
                            args '-u root:root -v oms-maven-repo:/root/.m2 -v /var/run/docker.sock:/var/run/docker.sock ' +
                                 '--add-host=host.docker.internal:host-gateway -e TESTCONTAINERS_HOST_OVERRIDE=host.docker.internal'
                            reuseNode true
                        }
                    }
                    steps {
                        dir('backend') {
                            sh 'mvn -B -ntp verify'
                        }
                    }
                    post {
                        always {
                            junit testResults: 'backend/target/surefire-reports/*.xml, backend/target/failsafe-reports/*.xml',
                                  allowEmptyResults: true
                            archiveArtifacts artifacts: 'backend/target/cucumber-reports/**', allowEmptyArchive: true
                            script {
                                // Cucumber Reports plugin is optional; skip gracefully if not installed.
                                try {
                                    cucumber jsonReportDirectory: 'backend/target/cucumber-reports',
                                             fileIncludePattern: '**/cucumber.json'
                                } catch (err) {
                                    echo "Cucumber Reports plugin not available: ${err}"
                                }
                            }
                            script {
                                if (fileExists('backend/target/site/jacoco/jacoco.xml') || fileExists('backend/target/jacoco.exec')) {
                                    try {
                                        jacoco(execPattern: 'backend/target/**/*.exec',
                                               classPattern: 'backend/target/classes',
                                               sourcePattern: 'backend/src/main/java')
                                    } catch (err) {
                                        echo "JaCoCo plugin not available: ${err}"
                                    }
                                }
                            }
                            // Give the workspace back to the Jenkins user (container ran as root)
                            sh 'chown -R $(stat -c %u:%g "$WORKSPACE") "$WORKSPACE/backend" || true'
                        }
                        success {
                            archiveArtifacts artifacts: 'backend/target/*.jar', fingerprint: true, allowEmptyArchive: false
                        }
                    }
                }

                stage('Frontend Build & Test') {
                    agent {
                        docker {
                            image 'node:20-alpine'
                            reuseNode true
                        }
                    }
                    environment {
                        // Container runs as the Jenkins uid with no writable HOME
                        HOME             = "${WORKSPACE}/.home"
                        npm_config_cache = "${WORKSPACE}/.npm"
                        CI               = 'true'
                    }
                    steps {
                        dir('frontend') {
                            sh 'npm ci --no-audit --no-fund'
                            sh 'npm test'
                            sh 'npm run build'
                        }
                    }
                    post {
                        always {
                            junit testResults: 'frontend/**/junit*.xml, frontend/test-results/**/*.xml',
                                  allowEmptyResults: true
                        }
                        success {
                            archiveArtifacts artifacts: 'frontend/dist/**', allowEmptyArchive: true
                        }
                    }
                }
            }
        }

        stage('Docker Build') {
            parallel {
                stage('Backend Image') {
                    steps {
                        sh '''
                            docker build --pull \
                              -t "$BACKEND_IMAGE:$IMAGE_TAG" \
                              -t "$BACKEND_IMAGE:latest" \
                              --label org.opencontainers.image.revision="$(git rev-parse HEAD)" \
                              backend
                        '''
                    }
                }
                stage('Frontend Image') {
                    steps {
                        sh '''
                            docker build --pull \
                              -t "$FRONTEND_IMAGE:$IMAGE_TAG" \
                              -t "$FRONTEND_IMAGE:latest" \
                              --label org.opencontainers.image.revision="$(git rev-parse HEAD)" \
                              frontend
                        '''
                    }
                }
            }
        }

        stage('Push') {
            when { expression { env.IS_MAIN == 'true' } }
            steps {
                withCredentials([usernamePassword(credentialsId: 'docker-registry-credentials',
                                                  usernameVariable: 'REGISTRY_USER',
                                                  passwordVariable: 'REGISTRY_PASSWORD')]) {
                    sh '''
                        REGISTRY_HOST="$(echo "$REGISTRY" | cut -d/ -f1)"
                        echo "$REGISTRY_PASSWORD" | docker login "$REGISTRY_HOST" -u "$REGISTRY_USER" --password-stdin
                        for img in "$BACKEND_IMAGE" "$FRONTEND_IMAGE"; do
                          docker push "$img:$IMAGE_TAG"
                          docker push "$img:latest"
                        done
                    '''
                }
            }
        }

        stage('Deploy') {
            when { expression { env.IS_MAIN == 'true' } }
            steps {
                // Uses the image: ${REGISTRY}/...:${IMAGE_TAG} entries in docker-compose.yml
                // will need to specify a deploy env
                sh '''
                    docker compose pull backend frontend || true
                    docker compose up -d --no-build --remove-orphans
                '''
            }
        }

        stage('Smoke Test') {
            when { expression { env.IS_MAIN == 'true' } }
            steps {
                sh '''
                    for i in $(seq 1 30); do
                      if curl -fsS http://localhost:8080/actuator/health | grep -q '"status":"UP"'; then
                        echo "Backend healthy"
                        curl -fsS -o /dev/null http://localhost:3000/ && echo "Frontend reachable"
                        exit 0
                      fi
                      echo "Waiting for backend ($i/30)..."
                      sleep 5
                    done
                    echo "Smoke test failed"
                    docker compose ps
                    docker compose logs --tail=200 backend
                    exit 1
                '''
            }
        }
    }

    post {
        always {
            sh 'docker logout "$(echo "$REGISTRY" | cut -d/ -f1)" >/dev/null 2>&1 || true'
            cleanWs(deleteDirs: true, disableDeferredWipeout: true, notFailBuild: true)
        }
        success {
            echo "Build ${env.IMAGE_TAG} succeeded."
        }
        failure {
            // Replace with mail/slackSend/etc. once a notification channel is configured.
            echo "FAILURE: ${env.JOB_NAME} #${env.BUILD_NUMBER} (${env.IMAGE_TAG}) - see ${env.BUILD_URL}"
        }
    }
}
