pipeline {
    agent any

    environment {
        // Cấu hình vùng & tài nguyên AWS
        AWS_REGION    = 'ap-southeast-1'
        ECR_REPO      = 'rentops-backend'
        ECS_CLUSTER   = 'rentops-cluster'
        ECS_SERVICE   = 'rentops-backend-service'
        DESIRED_COUNT = '2'

        // SonarQube URL
        SONAR_URL     = 'http://localhost:9000'

        // Java 22 Environment (Khớp với <java.version>22</java.version> trong pom.xml)
        JAVA_HOME     = '/usr/lib/jvm/java-22-openjdk-amd64'
        PATH          = "/usr/lib/jvm/java-22-openjdk-amd64/bin:${env.PATH}"
    }

    options {
        timeout(time: 45, unit: 'MINUTES')
        buildDiscarder(logRotator(numToKeepStr: '10'))
        disableConcurrentBuilds()
        skipDefaultCheckout(true)
    }

    stages {
        stage('Initialize & Resolve AWS Identity') {
            steps {
                echo '=== Bước 1: Khởi tạo & Lấy động AWS Account ID qua IAM Instance Profile ==='
                script {
                    env.AWS_ACCOUNT_ID = sh(
                        script: 'aws sts get-caller-identity --query Account --output text --no-cli-pager',
                        returnStdout: true
                    ).trim()

                    env.ECR_REGISTRY = "${env.AWS_ACCOUNT_ID}.dkr.ecr.${env.AWS_REGION}.amazonaws.com"
                    env.IMAGE_URI    = "${env.ECR_REGISTRY}/${env.ECR_REPO}"

                    echo "AWS Account ID nhận diện: ${env.AWS_ACCOUNT_ID}"
                    echo "ECR Target Image: ${env.IMAGE_URI}"
                }
            }
        }

        stage('Checkout SCM') {
            steps {
                echo '=== Bước 2: Kéo mã nguồn từ GitHub Repository ==='
                checkout scm
            }
        }

        stage('DevSecOps: Secret Scanning (Gitleaks)') {
            steps {
                echo '=== Bước 3: Quét lộ lọt Secret / Credentials / API Keys với Gitleaks ==='
                catchError(buildResult: 'SUCCESS', stageResult: 'UNSTABLE') {
                    sh '''
                        mkdir -p reports
                        gitleaks detect \
                            --source=. \
                            --verbose \
                            --redact \
                            --report-format json \
                            --report-path reports/gitleaks-report.json
                    '''
                }
                archiveArtifacts artifacts: 'reports/gitleaks-report.json', allowEmptyArchive: true
            }
        }

        stage('Build & Test Application (Maven)') {
            environment {
                // Tối ưu bộ nhớ JVM cho Maven trên EC2 t3.xlarge (4 vCPU, 16 GB RAM); giữ JIT C2 để chạy bộ test dài nhanh hơn
                JAVA_TOOL_OPTIONS  = '-Xmx2048m -XX:ReservedCodeCacheSize=512m'
                PROFILE_S3_ENABLED = 'false'
                PROFILE_S3_BUCKET  = 'rentops-storage-1v5fqp'
                PROFILE_S3_REGION  = 'ap-southeast-1'
                PROFILE_S3_URL_TTL = '10m'
                BREVO_API_KEY      = 'dummy-key'
                BREVO_SENDER_EMAIL = 'test@rentops.cloud'
            }
            steps {
                echo '=== Bước 4: Chuẩn bị khóa JWT & Biên dịch đóng gói với Maven (Java 22) ==='
                sh 'java -version'
                sh 'chmod +x ./mvnw'

                // Lấy cặp khóa RSA JWT bảo mật từ AWS SSM Parameter Store
                sh '''
                    mkdir -p src/main/resources/keys src/test/resources/keys
                    aws ssm get-parameter \
                        --name "/rentops/jwt/private-key" \
                        --with-decryption \
                        --region ${AWS_REGION} \
                        --query "Parameter.Value" \
                        --output text --no-cli-pager > src/main/resources/keys/crm-private.pem
                    aws ssm get-parameter \
                        --name "/rentops/jwt/public-key" \
                        --region ${AWS_REGION} \
                        --query "Parameter.Value" \
                        --output text --no-cli-pager > src/main/resources/keys/crm-public.pem
                    cp -f src/main/resources/keys/crm-private.pem src/test/resources/keys/test-private.pem
                    cp -f src/main/resources/keys/crm-public.pem src/test/resources/keys/test-public.pem
                '''

                // Chạy song song 4 fork Surefire (C1 JIT + tắt in log test ra console) + pha verify thực thi cứng cổng JaCoCo >= 70%
                sh '''
                    ./mvnw -B -T 1C verify \
                        -Dsurefire.forkCount=4 \
                        -Dsurefire.maxHeap=1792m \
                        -Dsurefire.contextCacheMaxSize=48 \
                        -Dsurefire.extraArgs=-XX:TieredStopAtLevel=1 \
                        -Duc4849.benchmark=false \
                        -Duc50.benchmark=false
                '''
            }
            post {
                always {
                    junit allowEmptyResults: true, testResults: 'target/surefire-reports/TEST-*.xml'
                    archiveArtifacts artifacts: 'target/surefire-reports/*.xml, target/site/jacoco/jacoco.xml', allowEmptyArchive: true
                }
            }
        }

        stage('SAST & Continuous Deployment') {
            parallel {
                stage('DevSecOps: Static Code Analysis (SonarQube)') {
                    steps {
                        echo '=== Bước 5: Phân tích chất lượng mã nguồn & Lỗ hổng SAST với SonarQube ==='
                        catchError(buildResult: 'SUCCESS', stageResult: 'UNSTABLE') {
                            withCredentials([string(credentialsId: 'sonarqube-token', variable: 'SONAR_TOKEN')]) {
                                sh '''
                                    ./mvnw org.sonarsource.scanner.maven:sonar-maven-plugin:sonar \
                                        -Dsonar.host.url=${SONAR_URL} \
                                        -Dsonar.token=${SONAR_TOKEN} \
                                        -Dsonar.projectKey=rentops-backend \
                                        -Dsonar.projectName=rentops-backend \
                                        -Dsonar.coverage.jacoco.xmlReportPaths=target/site/jacoco/jacoco.xml
                                '''
                            }
                        }
                    }
                }

                stage('Container Build & ECS Deployment') {
                    stages {
                        stage('Docker Build, Trivy & ECR') {
                            steps {
                                echo '=== Bước 6-8: Đóng gói Docker, Quét Trivy & Đẩy lên AWS ECR ==='
                                sh """
                                    mkdir -p reports
                                    DOCKER_BUILDKIT=1 docker build \
                                        -t ${env.IMAGE_URI}:${env.BUILD_NUMBER} \
                                        -t ${env.IMAGE_URI}:latest .

                                    trivy image \
                                        --severity HIGH,CRITICAL \
                                        --scanners vuln \
                                        --format table \
                                        --output reports/trivy-report.txt \
                                        --exit-code 0 \
                                        ${env.IMAGE_URI}:${env.BUILD_NUMBER}
                                    cat reports/trivy-report.txt

                                    aws ecr get-login-password --region ${env.AWS_REGION} --no-cli-pager | \
                                        docker login --username AWS --password-stdin ${env.ECR_REGISTRY}
                                    docker push ${env.IMAGE_URI}:${env.BUILD_NUMBER}
                                    docker push ${env.IMAGE_URI}:latest
                                """
                                archiveArtifacts artifacts: 'reports/trivy-report.txt', allowEmptyArchive: true
                            }
                        }

                        stage('Deploy to ECS Fargate') {
                            steps {
                                echo '=== Bước 9: Cập nhật ECS Fargate Service (Desired Count = 2) ==='
                                sh """
                                    aws ecs update-service \
                                        --cluster ${env.ECS_CLUSTER} \
                                        --service ${env.ECS_SERVICE} \
                                        --task-definition rentops-backend \
                                        --desired-count ${env.DESIRED_COUNT} \
                                        --force-new-deployment \
                                        --region ${env.AWS_REGION} \
                                        --no-cli-pager \
                                        --query 'service.{serviceName:serviceName,taskDefinition:taskDefinition,status:status,desiredCount:desiredCount}'
                                """
                            }
                        }

                        stage('Verify Deployment') {
                            steps {
                                echo '=== Bước 10: Chờ ECS Fargate Service đạt trạng thái ổn định (Steady State) ==='
                                sh """
                                    aws ecs wait services-stable \
                                        --cluster ${env.ECS_CLUSTER} \
                                        --services ${env.ECS_SERVICE} \
                                        --region ${env.AWS_REGION} \
                                        --no-cli-pager
                                """
                                echo 'Triển khai thành công! Backend API hiện đã hoạt động an toàn tại https://api.rentops.cloud'
                            }
                        }
                    }
                }
            }
        }
    }

    post {
        always {
            echo '=== Dọn dẹp Workspace & Docker Cache chống đầy ổ cứng 40 GB ==='
            sh """
                rm -rf reports || true
                rm -rf src/main/resources/keys src/test/resources/keys || true
                docker rmi ${env.IMAGE_URI}:${env.BUILD_NUMBER} || true
                docker image prune -f || true
                docker builder prune --keep-storage 5GB -f || true
            """
        }
        success {
            echo 'DevSecOps Pipeline CI/CD hoàn tất thành công 100%!'
        }
        failure {
            echo 'Pipeline gặp lỗi. Vui lòng kiểm tra log chi tiết từng Stage!'
        }
    }
}
